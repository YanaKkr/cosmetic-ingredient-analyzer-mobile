# Local Database Schema (SQLite)
Table `scan_history` in `incicheck.db`:
- `id` INTEGER PRIMARY KEY AUTOINCREMENT
- `created_at` TEXT (timestamp)
- `skin_type` TEXT (`normal` | `oily` | `dry` | `sensitive`)
- `input_summary` TEXT
- `result_summary` TEXT
- `details_text` TEXT
- `status` TEXT (`готово`)
