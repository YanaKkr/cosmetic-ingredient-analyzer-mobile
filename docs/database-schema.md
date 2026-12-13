# Local Database Schema — SQLite (`incicheck.db`)

Managed by `ScanDbHelper` (`SQLiteOpenHelper`) in `MainActivity.kt`.

## Table: `scan_history`
| Column | SQLite Type | Constraints | Description |
|---|---|---|---|
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | Unique local record ID |
| `created_at` | `TEXT` | `NOT NULL` | Timestamp formatted as `dd.MM.yyyy HH:mm` |
| `skin_type` | `TEXT` | `NOT NULL` | Selected skin type (`normal`, `oily`, `dry`, `sensitive`) |
| `input_summary` | `TEXT` | `NOT NULL` | User-entered INCI ingredient list |
| `result_summary` | `TEXT` | `NOT NULL` | Safety score (`X/100`) and summary text |
| `details_text` | `TEXT` | `NOT NULL` | Full per-ingredient breakdown for the details dialog |
| `status` | `TEXT` | `NOT NULL` | Record status (`готово`) |

## Persistence Rules
- Records are inserted **only** upon `200 OK` responses from `POST /api/v1/analyze`.
- Network errors (`NoConnection`, `Timeout`, `502`) are never stored.
- Users can list all records offline, open a read-only details modal, and delete individual records.
