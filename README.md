# INCI Check — AI-аналізатор складу косметики (Labs 1–7)

Мобільний Android-застосунок (Kotlin, Jetpack Compose, SQLite) із бекендом на Python (FastAPI + Google Gemini API) для перевірки косметичних інгредієнтів (INCI) з урахуванням типу шкіри користувача.

## Галузь та основний сценарій
- **Галузь:** Торгівля (споживчі товари та косметичний ритейл).
- **Сценарій:**
  1. Користувач вводить список інгредієнтів косметичного продукту (INCI) та обирає тип шкіри (`normal`, `oily`, `dry`, `sensitive`).
  2. Мобільний клієнт надсилає дані на FastAPI backend (`POST /api/v1/analyze`).
  3. AI-модель аналізує кожен компонент, повертає оцінку безпеки (`safety_score`), ризики та пояснення українською мовою, а результат зберігається у локальну базу даних SQLite.

---

## 1. Архітектура системи (ЛР 1, ЛР 2, ЛР 5)

1. **Android-клієнт (`app/src/main/java/com/yana/incicheck/MainActivity.kt`):**
   - **UI (Jetpack Compose):** головний екран аналізу складу (`Idle`, `Loading`, `Success`, `Error` + кнопка повтору `Retry`, захист від подвійного натискання) та вкладка локальної історії перевірок.
   - **Мережевий шар (Retrofit + OkHttp + Gson):** `ApiClient` та `InciApiService` для HTTP-запитів із таймаутами з'єднання (15 с) та читання (25 с).
   - **Локальна БД (SQLite / `SQLiteOpenHelper`):** клас `ScanDbHelper` керує таблицею `scan_history` у файлі `incicheck.db` для збереження, перегляду деталей та видалення результатів аналізу офлайн.
2. **Backend API (`backend/`):**
   - `main.py`: FastAPI-застосунок із маршрутами `GET /health` та `POST /api/v1/analyze`, генерацією `request_id` для кожного запиту, централізованим логуванням та обробкою помилок (`422`, `502`).
   - `models.py`: Pydantic v2 схеми запиту (`AnalyzeRequest`) та відповіді (`AnalyzeResponse`, `IngredientItem`) з валідацією вхідних даних.
   - `analyzer.py`: інтерфейс `IngredientAnalyzerProtocol` та дві реалізації — `GeminiIngredientAnalyzer` (запити до `gemini-3.5-flash-lite`) і `MockIngredientAnalyzer` (детерміновані відповіді для тестів).
   - `config.py`: завантаження змінних середовища (`GEMINI_API_KEY`, `ANALYZER_MODE`, `GEMINI_MODEL`) із файлу `.env`.
   - `tests/test_api.py`: набір із 6 автоматизованих unit/API тестів на `pytest`.

---

## 2. База знань та документація (`docs/`)
- `ai-instructions.md` — правила та обмеження для AI-асистентів під час розробки.
- `docs/project-overview.md` — опис предметної області, сценарію та стеку технологій.
- `docs/architecture.md` — архітектура системи, шари бекенду (DI) та потік даних.
- `docs/api-contract.md` — контракт ендпоінтів `GET /health` та `POST /api/v1/analyze`, приклади JSON і коди помилок.
- `docs/database-schema.md` — схема локальної таблиці SQLite `scan_history` та правила збереження.

---

## 3. Обробка невизначеності та безпека AI (ЛР 6)

1. **Контроль впевненості (Confidence Threshold):** якщо модель повертає `confidence < 0.6` для невідомого компонента (наприклад, `UnknownXyz123`), бекенд встановлює `risk_level = "unverified"`, прапорець `has_unverified = true`, а Android-інтерфейс відображає попередження користувачу.
2. **Немедичний дисклеймер:** кожен екран результату містить застереження, що аналіз має інформаційний характер і не є медичною чи дерматологічною порадою.
3. **Захист секретів:** ключ `GEMINI_API_KEY` зберігається виключно у `backend/.env` (додано до `.gitignore`) і не потрапляє у репозиторій.
4. **Збереження лише валідних даних:** у локальну SQLite-історію записуються тільки успішні відповіді (`200 OK`).

---

## 4. Покрокова інструкція запуску та перевірки

### Вимоги
- **Python 3.10+**
- **Android Studio** (з Android SDK та емулятором або Android-пристроєм)
- **API-ключ Google Gemini** (Google AI Studio)

### Крок 1. Клонування репозиторію
```bash
git clone [https://github.com/YanaKkr/cosmetic-ingredient-analyzer-mobile.git](https://github.com/YanaKkr/cosmetic-ingredient-analyzer-mobile.git)
cd cosmetic-ingredient-analyzer-mobile
```

### Крок 2. Налаштування та запуск Python Backend
1. Перейдіть у папку `backend`, створіть та активуйте віртуальне середовище:
   ```bash
   cd backend
   python3 -m venv venv
   source venv/bin/activate        # macOS / Linux
   # venv\Scripts\activate         # Windows
   ```
2. Встановіть залежності:
   ```bash
   pip install -r requirements.txt
   ```
3. Створіть `backend/.env` на основі `.env.example` і додайте ключ:
   ```env
   GEMINI_API_KEY=ваш_ключ_з_google_ai_studio
   ANALYZER_MODE=gemini
   GEMINI_MODEL=gemini-3.5-flash-lite
   ```
4. Запустіть сервер FastAPI:
   ```bash
   python -m uvicorn main:app --host 0.0.0.0 --port 8000
   ```
5. Відкрийте **`http://127.0.0.1:8000/docs`** у браузері для перевірки через Swagger UI.

### Крок 3. Запуск автотестів Backend (ЛР 5)
```bash
python -m pytest -v
```
Очікуваний результат: **`6 passed`**.

### Крок 4. Відкриття та запуск Android-застосунку в Android Studio
1. Відкрийте **Android Studio** -> **File → Open...** та виберіть кореневу папку проєкту.
2. Дочекайтеся завершення **Gradle Sync** і запустіть Android Emulator.
3. За потреби прокиньте порт сервера в емулятор:
   ```bash
   adb reverse tcp:8000 tcp:8000
   ```
4. Натисніть **Run (`▶`)** у верхній панелі Android Studio.

### Крок 5. Збірка APK (ЛР 7)
1. У меню Android Studio виберіть **Build → Generate App Bundles or APKs → Generate APKs** (або **Build → Build Bundle(s) / APK(s) → Build APK(s)**).
2. Готовий файл створюється за шляхом: `app/build/outputs/apk/debug/app-debug.apk`.
