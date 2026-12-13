# Project Overview — INCI Check

**INCI Check** is a mobile AI-assisted cosmetic ingredient analyzer designed for retail consumers to evaluate cosmetic product formulas (INCI lists) before purchase.

## Core User Scenario
1. The user enters a comma-separated list of cosmetic ingredients (INCI) and selects their skin type (`normal`, `oily`, `dry`, `sensitive`).
2. The Android app validates the input and sends a `POST /api/v1/analyze` request to the FastAPI backend.
3. The backend queries Google Gemini (`gemini-3.5-flash-lite`) with a structured JSON prompt tailored to the user's skin type.
4. The app displays a safety score (`0–100`), a Ukrainian summary, per-ingredient risk breakdowns, and warnings for unverified components (`confidence < 0.6`), while saving the result locally in SQLite for offline viewing.

## Technology Stack
- **Mobile Client:** Kotlin, Jetpack Compose, Material 3, Retrofit 2, OkHttp, Gson, SQLite (`SQLiteOpenHelper`).
- **Backend Server:** Python 3.11, FastAPI, Uvicorn, Pydantic v2, `google-genai`, `pytest`.
- **AI Model:** Google Gemini API (`gemini-3.5-flash-lite`).
