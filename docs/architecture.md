# System Architecture
- **Android Client (`app/`):** Jetpack Compose UI (`Idle`, `Loading`, `Success`, `Error`), Retrofit/OkHttp HTTP client, and `SQLiteOpenHelper` local scan history (`scan_history` table).
- **Backend API (`backend/`):** FastAPI (`POST /api/v1/analyze`, `GET /health`), Pydantic v2 validation, interface-based DI (`IngredientAnalyzerProtocol` with `GeminiIngredientAnalyzer` and `MockIngredientAnalyzer`), and `request_id` tracing.
