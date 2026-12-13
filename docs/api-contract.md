# API Contract — INCI Check Backend

Base URL (Local): `http://127.0.0.1:8000` (or `http://10.0.2.2:8000` from Android Emulator)

## 1. Health Check
- **Endpoint:** `GET /health`
- **Response (`200 OK`):**
```json
{
  "status": "ok",
  "mode": "gemini",
  "model": "gemini-3.5-flash-lite"
}
```

## 2. Analyze Ingredients
- **Endpoint:** `POST /api/v1/analyze`
- **Request Body (`application/json`):**
```json
{
  "ingredients": "Aqua, Glycerin, Niacinamide, Parfum, UnknownXyz123",
  "skin_type": "sensitive"
}
```
  - `ingredients` (`string`, required): Comma-separated INCI ingredients (min 3 characters).
  - `skin_type` (`string`, required): One of `"normal"`, `"oily"`, `"dry"`, `"sensitive"`.

- **Success Response (`200 OK`):**
```json
{
  "request_id": "3b033ff2",
  "safety_score": 60,
  "summary": "Засіб містить корисні компоненти, проте парфум та невідомий інгредієнт потребують обережності для чутливої шкіри.",
  "has_unverified": true,
  "items": [
    {
      "name": "Niacinamide",
      "role": "Захисний та заспокійливий компонент",
      "risk_level": "low",
      "confidence": 1.0,
      "note": "Допомагає відновлювати ліпідний бар'єр шкіри."
    },
    {
      "name": "UnknownXyz123",
      "role": "Невідомий компонент",
      "risk_level": "unverified",
      "confidence": 0.2,
      "note": "Компонент не вдалося надійно ідентифікувати."
    }
  ]
}
```

- **Error Responses:**
  - `422 Unprocessable Entity`: Empty `ingredients` or invalid `skin_type`.
  - `502 Bad Gateway`: Upstream AI provider timeout, invalid JSON from model, or API failure.
