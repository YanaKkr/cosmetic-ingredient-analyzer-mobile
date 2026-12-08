import uuid
from fastapi import FastAPI, Depends, HTTPException, Request
from fastapi.responses import JSONResponse
from config import settings
from models import AnalyzeRequest, AnalyzeResponse
from analyzer import (
    IngredientAnalyzerProtocol,
    GeminiIngredientAnalyzer,
    MockIngredientAnalyzer,
    AnalyzerError,
    preprocess_inci,
    postprocess_result,
)

app = FastAPI(title="INCI Check API", version="1.0.0")

def get_analyzer() -> IngredientAnalyzerProtocol:
    if settings.use_mock_ai:
        return MockIngredientAnalyzer()
    return GeminiIngredientAnalyzer(settings.gemini_api_key, settings.model_name)

@app.exception_handler(AnalyzerError)
async def analyzer_error_handler(request: Request, exc: AnalyzerError):
    return JSONResponse(
        status_code=502,
        content={"detail": "Сервіс AI тимчасово недоступний. Спробуйте пізніше."},
    )

@app.get("/health")
def health_check():
    return {
        "status": "ok",
        "mode": "mock" if settings.use_mock_ai else "gemini",
        "model": settings.model_name,
    }

@app.post("/api/v1/analyze", response_model=AnalyzeResponse)
def analyze_ingredients(
    payload: AnalyzeRequest,
    analyzer: IngredientAnalyzerProtocol = Depends(get_analyzer),
):
    request_id = str(uuid.uuid4())[:8]
    try:
        cleaned = preprocess_inci(payload.ingredients)
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e))

    raw_result = analyzer.analyze(cleaned, payload.skin_type)
    return postprocess_result(raw_result, request_id)
