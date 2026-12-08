from fastapi.testclient import TestClient
from main import app, get_analyzer
from analyzer import MockIngredientAnalyzer, AnalyzerError

client = TestClient(app)
app.dependency_overrides[get_analyzer] = lambda: MockIngredientAnalyzer()

def test_health():
    res = client.get("/health")
    assert res.status_code == 200
    assert res.json()["status"] == "ok"

def test_analyze_valid_ingredients():
    res = client.post("/api/v1/analyze", json={"ingredients": "Aqua, Glycerin, Niacinamide", "skin_type": "normal"})
    assert res.status_code == 200
    data = res.json()
    assert data["safety_score"] == 78
    assert data["has_unverified"] is False
    assert len(data["items"]) == 3

def test_analyze_sensitive_skin_flag():
    res = client.post("/api/v1/analyze", json={"ingredients": "Aqua, Parfum", "skin_type": "sensitive"})
    assert res.status_code == 200
    parfum = res.json()["items"][1]
    assert parfum["risk_level"] == "high"

def test_analyze_unverified_ingredient():
    res = client.post("/api/v1/analyze", json={"ingredients": "Aqua, XyzUnknown123", "skin_type": "dry"})
    assert res.status_code == 200
    assert res.json()["has_unverified"] is True
    assert res.json()["items"][1]["risk_level"] == "unverified"

def test_analyze_empty_rejected():
    res = client.post("/api/v1/analyze", json={"ingredients": "  ", "skin_type": "normal"})
    assert res.status_code == 422

def test_analyze_controlled_provider_error():
    class BrokenAnalyzer:
        def analyze(self, ingredients, skin_type):
            raise AnalyzerError("Timeout")
    app.dependency_overrides[get_analyzer] = lambda: BrokenAnalyzer()
    res = client.post("/api/v1/analyze", json={"ingredients": "Aqua, Glycerin", "skin_type": "normal"})
    assert res.status_code == 502
    assert "Сервіс AI тимчасово недоступний" in res.json()["detail"]
    app.dependency_overrides[get_analyzer] = lambda: MockIngredientAnalyzer()
