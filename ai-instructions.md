# AI Assistant Instructions & Project Rules (INCI Check)

1. **Architecture & Stack Boundaries:**
   - Keep the Android client strictly in Kotlin + Jetpack Compose (`app/src/main/java/com/yana/incicheck/MainActivity.kt`) using Retrofit + OkHttp and local `SQLiteOpenHelper` (`incicheck.db`). Do not introduce XML layouts or Room unless explicitly requested.
   - Keep the Python backend in `backend/` using FastAPI, Pydantic v2, and the `IngredientAnalyzerProtocol` Dependency Injection pattern (`GeminiIngredientAnalyzer` vs `MockIngredientAnalyzer`).

2. **Security & Secrets:**
   - Never hardcode `GEMINI_API_KEY` or tokens in source files. Read all secrets strictly from `backend/.env` via `backend/config.py`.
   - Ensure `backend/.env` and `backend/venv` remain in `.gitignore`.

3. **AI Reliability & Guardrails:**
   - Enforce a confidence threshold of `0.6`: any ingredient returned with `confidence < 0.6` must be flagged as `risk_level = "unverified"` and set `has_unverified = true` in the response.
   - Every analysis result displayed in the mobile UI must include a non-medical disclaimer stating that recommendations are informational and do not replace a dermatologist.

4. **Local Persistence Rules:**
   - Only persist successful (`200 OK`) analysis responses into SQLite `scan_history`. Never save network timeouts, `422` validation errors, or `502` provider errors into local history.
