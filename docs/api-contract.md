# API Contract
- `GET /health` -> `{"status": "ok", "mode": "gemini"|"mock", "model": "gemini-3.5-flash-lite"}`
- `POST /api/v1/analyze`
  - **Request:** `{"ingredients": "Aqua, Glycerin", "skin_type": "sensitive"}`
  - **Response (200):** `{"request_id": "...", "safety_score": 0-100, "summary": "...", "has_unverified": bool, "items": [{"name", "role", "risk_level", "confidence", "note"}]}`
  - **Errors:** `422` (invalid input), `502` (AI service unavailable).
