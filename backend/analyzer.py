import json
from typing import Protocol, List
from google import genai
from google.genai import types
from models import IngredientItem

class AnalyzerError(Exception):
    pass

class IngredientAnalyzerProtocol(Protocol):
    def analyze(self, ingredients: List[str], skin_type: str) -> dict:
        ...

class MockIngredientAnalyzer:
    def analyze(self, ingredients: List[str], skin_type: str) -> dict:
        items = []
        for raw in ingredients:
            name = raw.strip()
            low = name.lower()
            if "aqua" in low or "glycerin" in low or "niacinamide" in low:
                items.append({
                    "name": name,
                    "role": "Зволоження / базовий компонент",
                    "risk_level": "low",
                    "confidence": 0.96,
                    "note": "Безпечний та добре переноситься."
                })
            elif "parfum" in low or "alcohol" in low or "retinol" in low:
                risk = "high" if skin_type == "sensitive" else "moderate"
                items.append({
                    "name": name,
                    "role": "Ароматизатор / актив",
                    "risk_level": risk,
                    "confidence": 0.91,
                    "note": f"Може викликати подразнення для типу шкіри: {skin_type}."
                })
            else:
                items.append({
                    "name": name,
                    "role": "Невідомий компонент",
                    "risk_level": "unverified",
                    "confidence": 0.35,
                    "note": "Інгредієнт не розпізнано — перевірте правопис на етикетці."
                })
        return {
            "safety_score": 78,
            "summary": f"Аналіз для типу шкіри ({skin_type}): перевірено {len(items)} компонентів.",
            "items": items,
        }

class GeminiIngredientAnalyzer:
    def __init__(self, api_key: str, model_name: str):
        if not api_key:
            raise AnalyzerError("GEMINI_API_KEY is not configured")
        self.client = genai.Client(api_key=api_key)
        self.model_name = model_name

    def analyze(self, ingredients: List[str], skin_type: str) -> dict:
        prompt = (
            f"Analyze these cosmetic INCI ingredients for skin type '{skin_type}': {', '.join(ingredients)}. "
            "Respond ONLY with valid JSON matching this schema: "
            '{"safety_score": int (0-100), "summary": "short Ukrainian summary (2 sentences, non-medical)", '
            '"items": [{"name": str, "role": str (in Ukrainian), '
            '"risk_level": "low"|"moderate"|"high"|"unverified", '
            '"confidence": float (0.0-1.0), "note": str (in Ukrainian)}]}. '
            "If an ingredient is gibberish or unknown INCI, set risk_level='unverified' and confidence < 0.5."
        )
        try:
            response = self.client.models.generate_content(
                model=self.model_name,
                contents=prompt,
                config=types.GenerateContentConfig(
                    response_mime_type="application/json",
                    temperature=0.2,
                ),
            )
            return json.loads(response.text)
        except Exception as e:
            raise AnalyzerError(f"AI service unavailable: {str(e)}")

def preprocess_inci(raw_text: str) -> List[str]:
    parts = [p.strip() for p in raw_text.replace("\n", ",").split(",") if p.strip()]
    if not parts:
        raise ValueError("Список інгредієнтів порожній після очищення.")
    return parts

def postprocess_result(raw_data: dict, request_id: str) -> dict:
    processed_items = []
    has_unverified = False
    for item in raw_data.get("items", []):
        conf = float(item.get("confidence", 0.5))
        risk = item.get("risk_level", "unverified")
        note = item.get("note", "")
        if conf < 0.6 or risk == "unverified":
            risk = "unverified"
            has_unverified = True
            if "перевірте" not in note.lower():
                note += " (Низька впевненість AI — перевірте назву на етикетці)."
        processed_items.append(
            IngredientItem(
                name=item.get("name", "Unknown"),
                role=item.get("role", "Не визначено"),
                risk_level=risk,
                confidence=round(conf, 2),
                note=note.strip(),
            )
        )
    return {
        "request_id": request_id,
        "safety_score": int(raw_data.get("safety_score", 50)),
        "summary": raw_data.get("summary", "Аналіз завершено."),
        "has_unverified": has_unverified,
        "items": processed_items,
    }
