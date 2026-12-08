from pydantic import BaseModel, Field
from typing import List, Literal

SkinType = Literal["normal", "oily", "dry", "sensitive"]

class AnalyzeRequest(BaseModel):
    ingredients: str = Field(..., min_length=3, max_length=3000)
    skin_type: SkinType = "normal"

class IngredientItem(BaseModel):
    name: str
    role: str
    risk_level: Literal["low", "moderate", "high", "unverified"]
    confidence: float
    note: str

class AnalyzeResponse(BaseModel):
    request_id: str
    safety_score: int
    summary: str
    has_unverified: bool
    items: List[IngredientItem]
