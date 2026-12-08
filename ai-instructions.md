# AI Assistant Rules for INCI Check
1. Keep MVP scope minimal: single-screen Compose UI + FastAPI backend.
2. Never hardcode API keys; load `GEMINI_API_KEY` from `backend/.env`.
3. Enforce confidence threshold (`< 0.6` -> `risk_level="unverified"`, `has_unverified=true`).
4. Include a non-medical disclaimer on all analysis outputs.
5. Save only successful analyses (`200 OK`) to local SQLite history.
