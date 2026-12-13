# System Architecture — INCI Check

## Client-Server Flow
`Android App (MainActivity.kt)` -> `Retrofit / OkHttp (15s connect, 25s read timeout)` -> `FastAPI (backend/main.py)` -> `Pydantic Validation (backend/models.py)` -> `IngredientAnalyzerProtocol (backend/analyzer.py)` -> `Google Gemini API` -> `JSON Response` -> `Compose UI + SQLite (ScanDbHelper)`

## Backend Layers (Refactored with Dependency Injection)
- `backend/config.py`: Loads `GEMINI_API_KEY`, `ANALYZER_MODE` (`gemini` or `mock`), and `GEMINI_MODEL` from `.env`.
- `backend/models.py`: Defines `AnalyzeRequest`, `IngredientItem`, and `AnalyzeResponse` with input validation (`skin_type` enum and non-empty `ingredients`).
- `backend/analyzer.py`: Defines `IngredientAnalyzerProtocol`, `AnalyzerError`, `GeminiIngredientAnalyzer` (live AI calls + confidence `< 0.6` enforcement), and `MockIngredientAnalyzer` (deterministic offline testing).
- `backend/main.py`: FastAPI routes (`GET /health`, `POST /api/v1/analyze`), `request_id` generation, request timing logs, and centralized `502 Bad Gateway` exception handling.
- `backend/tests/test_api.py`: 6 automated `pytest` contract and integration tests.

## Mobile Client Structure
- `MainActivity.kt`: Single-activity Compose architecture containing UI state management (`Idle`, `Loading`, `Success`, `Error` + `Retry`), `ApiClient` Retrofit singleton, and `ScanDbHelper` SQLite persistence.
