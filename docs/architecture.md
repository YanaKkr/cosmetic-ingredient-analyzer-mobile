# System Architecture — INCI Check

## 1. High-Level Overview & System Boundaries

**INCI Check** is a three-tier AI-assisted mobile application designed for cosmetic retail consumers to evaluate cosmetic product ingredient lists (INCI) tailored to their skin type (`normal`, `oily`, `dry`, `sensitive`).

1. **Mobile Client (Android):** Built with Kotlin and Jetpack Compose (`MainActivity.kt`), responsible for user input, client-side validation, UI state management, HTTP communication via Retrofit/OkHttp, and offline local persistence via SQLite (`SQLiteOpenHelper`).
2. **Backend API Server (Python):** Built with FastAPI and Uvicorn (`backend/`), responsible for request validation (Pydantic v2), request tracing (`request_id`), dependency injection of the AI analyzer, confidence threshold enforcement (`< 0.6`), and standardized HTTP error mapping (`422`, `502`).
3. **External AI Component:** Google Gemini API (`gemini-3.5-flash-lite`), invoked exclusively from the backend server to classify ingredient roles, assess skin-type compatibility, assign per-ingredient confidence scores, and generate Ukrainian explanations.

---

## 2. End-to-End Data Flow Diagram

```text
+-----------------------------------------------------------------------------------+
|                        ANDROID CLIENT (Kotlin / Jetpack Compose)                  |
|                                                                                   |
|  [Compose UI: Analyze Tab]                                                        |
|   - INCI text input (min 3 chars)                                                 |
|   - Skin type selector: normal | oily | dry | sensitive                           |
|   - States: Idle -> Loading (button locked) -> Success | Error (+ Retry)         |
|          |                                                    ^                   |
|          v                                                    |                   |
|  [Retrofit + OkHttp Client (ApiClient)]                       |                   |
|   - Connect timeout: 15s | Read timeout: 25s                  |                   |
|   - Base URL: [http://10.0.2.2:8000](http://10.0.2.2:8000) (or 127.0.0.1:8000 via adb)|                   |
+----------|----------------------------------------------------|-------------------+
           | HTTP POST /api/v1/analyze                          | HTTP 200 OK (JSON)
           | JSON: {"ingredients": "...", "skin_type": "..."}   | or 422 / 502 Error
           v                                                    |
+-----------------------------------------------------------------------------------+
|                        PYTHON BACKEND SERVER (FastAPI / Uvicorn)                  |
|                                                                                   |
|  [API Layer: backend/main.py]                                                     |
|   - Generates UUID request_id & measures execution latency                        |
|   - GET /health  --> returns status, active mode (gemini/mock), model name        |
|   - POST /api/v1/analyze --> validates payload via Pydantic (AnalyzeRequest)      |
|          |                                                                        |
|          v                                                                        |
|  [Service / DI Layer: backend/analyzer.py — IngredientAnalyzerProtocol]           |
|   - Switched via ANALYZER_MODE in backend/.env (backend/config.py)                |
|   - Enforces confidence threshold: if confidence < 0.6 -> risk_level="unverified" |
|   - Catches provider exceptions -> raises AnalyzerError -> HTTP 502 Bad Gateway   |
+----------|----------------------------------------------------^-------------------+
           | HTTPS (google-genai SDK)                           | Structured JSON
           v                                                    |
+-----------------------------------------------------------------------------------+
|                     EXTERNAL AI PROVIDER (Google Gemini API)                      |
|   - Model: gemini-3.5-flash-lite                                                  |
|   - Evaluates INCI safety_score (0-100), summary, per-ingredient role/risk/note   |
+-----------------------------------------------------------------------------------+
```

### Local Offline Persistence Flow (Success Path Only)
```text
[HTTP 200 OK AnalyzeResponse]
        |
        v
[ScanDbHelper (SQLiteOpenHelper -> incicheck.db)]
   - Inserts row into table `scan_history` (status = "готово")
   - Failed requests (422, 502, Timeout, NoConnection) are NEVER persisted
        |
        v
[Compose UI: History Tab ("Історія (N)")]
   - Offline read: getAllScans() -> displays cards sorted newest-first
   - Detail modal: read-only full ingredient breakdown (no re-query to AI)
   - Delete action: deleteScan(id) -> removes row from SQLite
```

---

## 3. Component & Layer Breakdown

### 3.1 Mobile Client Layer (`app/src/main/java/com/yana/incicheck/MainActivity.kt`)

| Component / Class | Responsibility | Key Implementation Details |
|---|---|---|
| `MainActivity` | Entry point & Compose host | Sets up Material 3 theme and initializes `ScanDbHelper` and `ApiClient`. |
| `InciCheckApp` (Composable) | Root navigation & state holder | Manages tab switching (`Аналіз складу` vs `Історія (N)`), input state, selected `skinType`, `isLoading`, `result`, `errorMessage`, and `historyList`. |
| `InciApiService` | Retrofit API interface | Declares `@POST("api/v1/analyze") suspend fun analyzeIngredients(@Body request: AnalyzeRequest): AnalyzeResponse`. |
| `ApiClient` | HTTP client singleton | Configures `OkHttpClient` with `15s` connect timeout and `25s` read timeout; converts JSON via `GsonConverterFactory`. |
| `AnalyzeRequest` / `AnalyzeResponse` / `IngredientItem` | Network DTO models | Mirrors backend Pydantic schemas (`ingredients`, `skin_type`, `request_id`, `safety_score`, `summary`, `has_unverified`, `items`). |
| `ScanDbHelper` | Local SQLite data access layer | Extends `SQLiteOpenHelper` (`incicheck.db`, version 1). Encapsulates `insertScan()`, `getAllScans()`, and `deleteScan()` away from UI composables. |

### 3.2 Backend Server Layers (`backend/`)

| Layer | File | Classes / Functions | Responsibility |
|---|---|---|---|
| **Configuration** | `backend/config.py` | `Settings`, `get_settings()` | Loads `GEMINI_API_KEY`, `ANALYZER_MODE` (`gemini` or `mock`), and `GEMINI_MODEL` (`gemini-3.5-flash-lite`) from `.env`. |
| **Data & Validation** | `backend/models.py` | `SkinType`, `RiskLevel`, `AnalyzeRequest`, `IngredientItem`, `AnalyzeResponse` | Enforces input validation rules (non-empty `ingredients` min 3 chars, valid `skin_type` enum) and output JSON schema; returns HTTP `422` on invalid input. |
| **Domain / AI Interface** | `backend/analyzer.py` | `IngredientAnalyzerProtocol`, `AnalyzerError` | Defines the abstract analyzer contract (`analyze(ingredients, skin_type)`) and domain exception decoupled from FastAPI HTTP responses. |
| **AI Providers** | `backend/analyzer.py` | `GeminiIngredientAnalyzer`, `MockIngredientAnalyzer` | `GeminiIngredientAnalyzer` calls Google Gemini API and enforces `confidence < 0.6` -> `unverified`. `MockIngredientAnalyzer` returns deterministic offline responses for testing. |
| **API & Composition Root** | `backend/main.py` | `app`, `get_analyzer()`, `health_check()`, `analyze_ingredients()` | Wires Dependency Injection via FastAPI `Depends`, generates `request_id`, logs request latency, and maps `AnalyzerError` to HTTP `502 Bad Gateway`. |
| **Automated Tests** | `backend/tests/test_api.py` | 6 `pytest` test cases | Tests `/health`, valid analysis, `sensitive` skin handling, `unverified` flag (`confidence < 0.6`), `422` empty rejection, and `502` provider failure. |

---

## 4. API Specification Summary

### Endpoints

| Method | Endpoint | Description | Request Body | Success Response | Error Codes |
|---|---|---|---|---|---|
| `GET` | `/health` | Server & AI provider health check | None | `200 OK`: `{"status": "ok", "mode": "gemini", "model": "gemini-3.5-flash-lite"}` | — |
| `POST` | `/api/v1/analyze` | Analyze INCI ingredient list for selected skin type | `{"ingredients": "...", "skin_type": "sensitive"}` | `200 OK`: `AnalyzeResponse` JSON object | `422` (validation error), `502` (AI provider failure) |

### JSON Data Models

#### Request Schema (`AnalyzeRequest`)
| Field | Type | Required | Constraints / Allowed Values |
|---|---|---|---|
| `ingredients` | `string` | Yes | Non-empty string, minimum 3 characters after trimming whitespace. |
| `skin_type` | `string` | Yes | `"normal"`, `"oily"`, `"dry"`, `"sensitive"` (defaults to `"normal"` if omitted). |

#### Response Schema (`AnalyzeResponse`)
| Field | Type | Description |
|---|---|---|
| `request_id` | `string` | 8-character unique identifier generated per request for log tracing. |
| `safety_score` | `integer` | Overall cosmetic formula safety score from `0` to `100` for the chosen skin type. |
| `summary` | `string` | Concise Ukrainian summary explaining suitability and key risks. |
| `has_unverified` | `boolean` | `true` if at least one ingredient has `confidence < 0.6` (`risk_level == "unverified"`). |
| `items` | `array<IngredientItem>` | Detailed per-ingredient breakdown list. |

#### Nested Item Schema (`IngredientItem`)
| Field | Type | Description |
|---|---|---|
| `name` | `string` | Normalized INCI ingredient name. |
| `role` | `string` | Functional cosmetic role in Ukrainian (e.g., *Зволожувач*, *Антиоксидант*). |
| `risk_level` | `string` | One of `"low"`, `"moderate"`, `"high"`, or `"unverified"`. |
| `confidence` | `float` | Model recognition confidence from `0.0` to `1.0`. Values `< 0.6` force `risk_level = "unverified"`. |
| `note` | `string` | Ukrainian explanation of skin impact or irritation risk. |

---

## 5. Local Database Schema — SQLite (`incicheck.db`)

Managed exclusively by `ScanDbHelper` (`SQLiteOpenHelper`, database version `1`).

### Table: `scan_history`

| Column Name | SQLite Data Type | Constraints | Stored Value / Format | Used In |
|---|---|---|---|---|
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | Auto-incremented unique row ID | List item key, delete query (`WHERE id = ?`) |
| `created_at` | `TEXT` | `NOT NULL` | Timestamp formatted as `dd.MM.yyyy HH:mm` | History list header, details modal title |
| `skin_type` | `TEXT` | `NOT NULL` | `"normal"`, `"oily"`, `"dry"`, or `"sensitive"` | History card metadata, details modal |
| `input_summary` | `TEXT` | `NOT NULL` | User-submitted INCI ingredient string | History card title, details modal |
| `result_summary` | `TEXT` | `NOT NULL` | `"Оцінка: {safety_score}/100 — {summary}"` | History card preview, details modal |
| `details_text` | `TEXT` | `NOT NULL` | Formatted multi-line list of all `IngredientItem` entries (`name`, `risk_level`, `confidence`, `note`) | Read-only details modal dialog |
| `status` | `TEXT` | `NOT NULL` | Fixed string `"готово"` | History card status badge |

### Data Persistence & Security Rules
- **Write Policy:** Rows are inserted **only** after a verified `200 OK` response is parsed in `MainActivity.kt`.
- **Excluded Data:** Network exceptions, HTTP `422`/`502` error payloads, backend URLs, `GEMINI_API_KEY`, and device/user identifiers are never stored in SQLite.
- **Immutability:** Saved records are read-only; opening a record in the details dialog reads `details_text` directly from SQLite without making network calls.

---

## 6. Reliability, Timeouts & Security Guardrails

| Mechanism | Layer | Configuration / Behavior |
|---|---|---|
| **Network Timeouts** | Mobile (`OkHttpClient`) | `15 seconds` connect timeout, `25 seconds` read timeout; prevents infinite UI hangs. |
| **Duplicate Request Lock** | Mobile (`Compose UI`) | `isLoading` disables the **Аналізувати** button while a request is in flight. |
| **Graceful Error Recovery** | Mobile (`Compose UI`) | Preserves user text on failure and displays a red error card with a **Повторити (Retry)** button. |
| **Confidence Guardrail** | Backend (`analyzer.py`) | Forces `risk_level = "unverified"` and `has_unverified = true` whenever `confidence < 0.6`. |
| **Non-Medical Disclaimer** | Mobile (`Compose UI`) | Displayed on every analysis result screen clarifying informational-only purpose. |
| **Secret Isolation** | Backend (`.env` + `.gitignore`) | `GEMINI_API_KEY` is stored only on the server in `backend/.env` and excluded from Git commits. |
| **Minimal Android Permissions** | Mobile (`AndroidManifest.xml`) | Requests only `android.permission.INTERNET`. |

