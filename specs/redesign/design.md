# Spendr redesign: design

Status: approved on 2026-12-22.
Meets the [requirements](requirements.md). The stack stays the same: plain HTML, CSS and JavaScript, Java 17 with Javalin, and SQLite.

## Overview

```mermaid
flowchart LR
  P[Six pages + layout.js] -->|JSON over HTTP| R[Routes]
  R --> S[Stores: SQL]
  R --> C[Calculators: no SQL]
  J[Recurring job] --> S
  S --> D[(SQLite)]
```

- **Routes** check the session, read input and send JSON.
- **Stores** hold all SQL. Every query on personal records filters by `user_id`.
- **Calculators** receive plain values and today's date, so they are easy to test.

## Pages

Satisfies [R1](requirements.md#r1-shared-layout), [R6](requirements.md#r6-clear-errors).

One HTML file per section, matching the `settings.html` address in the screenshots.

| File | Purpose |
|---|---|
| `index.html` | Overview |
| `expenses.html`, `budgets.html`, `coach.html`, `recurring.html`, `settings.html` | The other sections |
| `report.html` | Printable monthly report |
| `app.css` | Shared theme, taken from the current dashboard styles |
| `layout.js` | Draws the sidebar and top bar, checks the session, handles Sign Out |
| `money.js` | Formats amounts and converts them for display |
| `chart.js` | Weekly graph |
| `how.html` | Explains the formulas |
| `api.js` | Existing request helper |

On phones the sidebar opens from a menu button. The weekly graph and donut are drawn as SVG with our own code, so no chart library is needed. Student text is always added with `textContent`.

Guests can use every section. In Settings, the profile and password cards are replaced by "Save as Account".

## Database

Satisfies [R3](requirements.md#r3-keep-existing-data) and the storage part of every section. Amounts are always NTD.

**Changed**

| Table | New columns |
|---|---|
| `expenses` | `expense_time` (HH:MM, empty for old and auto-logged records), `recurring_id` (empty unless it came from a recurring item) |

**New**

| Table | Columns | Notes |
|---|---|---|
| `settings` | `user_id` PK, `student_id`, `school`, `display_currency`, `default_budget`, `alert_threshold`, `auto_reset`, `alert_daily`, `alert_overspend`, `alert_streak`, `alert_autolog` | A missing row means the defaults |
| `category_budgets` | `user_id`, `month`, `category`, `amount` | PK is user, month and category |
| `month_setup` | `user_id`, `month`, `notice` | Marks a month as prepared, so it happens once |
| `recurring_items` | `id`, `user_id`, `name`, `category`, `amount`, `frequency`, `due_day`, `due_month`, `auto_log`, `auto_log_from`, `created_on` | `due_day` is 1 to 31, or 1 (Monday) to 7 for weekly. `due_month` is for yearly |
| `recurring_logs` | `recurring_id`, `due_date`, `expense_id` | PK is item and due date |
| `currency_rates` | `code` PK, `per_ntd`, `updated_on` | Set in `Database.saveCurrencyRates`, updated by hand |

`Database.java` adds these in the same single transaction it uses now, so a failed upgrade changes nothing.

## Server classes

| Class | Responsibility | Satisfies |
|---|---|---|
| `Main` | Start the server, error handling | R6 |
| `AuthRoutes`, `ExpenseRoutes`, `BudgetRoutes`, `CoachRoutes`, `RecurringRoutes`, `SettingsRoutes` | Endpoints for one section each | R2 |
| `FinanceStore` (existing) | Expenses and totals | R10, R11, R12 |
| `BudgetStore` | Monthly and category budgets, new-month setup | R13, R14, R15 |
| `RecurringStore` | Recurring items and their logs | R22, R23, R24 |
| `SettingsStore` | Profile, preferences, rates, delete records | R5, R25, R26, R27, R29 |
| `BudgetCoach` (existing) | Safe-to-spend, forecast, pacing | R16, R17 |
| `SpendingStats` | Velocity, streak and best streak, weekday peak, weekly trend | R8, R18, R19, R20 |
| `InsightWriter` | Category tips and alerts from fixed rules | R9, R21 |
| `DueDates` | Works out due dates, including short months | R22 |
| `RecurringJob` | Logs due bills | R23 |
| `CsvWriter` | Safe CSV output | R28 |
| `Web` | Session cookie and input helpers shared by the routes | R2, R6 |

## API

Satisfies [R2](requirements.md#r2-real-private-data). Everything below needs a session. Errors are `{ "error": "..." }`.

| Method | Endpoint | Use |
|---|---|---|
| GET | `/api/overview?month=` | All Overview cards, trend and alerts |
| GET | `/api/expenses?q=&category=&range=` | Matching expenses and their summary |
| POST, PUT, DELETE | `/api/expenses`, `/api/expenses/{id}` | Add, edit, delete |
| GET | `/api/expenses/export` | CSV download |
| GET, PUT | `/api/budget?month=`, `/api/budget` | Monthly limit and category spending |
| PUT | `/api/budget/categories` | Save category budgets |
| GET | `/api/coach?month=` | Smart Coach cards and tips |
| GET, POST | `/api/recurring` | Items with summary, add item |
| PUT, DELETE | `/api/recurring/{id}` | Edit, delete |
| POST | `/api/recurring/{id}/log` | Log now |
| GET, PUT | `/api/settings/profile`, `/api/settings/preferences`, `/api/settings/alerts` | Settings cards |
| PUT | `/api/settings/password` | Change password |
| DELETE | `/api/settings/records` | Delete all records |
| GET | `/api/rates` | Display rates and their date |
| GET | `/api/report?month=` | Data for the printable report |

`GET /api/expenses` changes from a list to an object with `items` and `summary`. `/api/dashboard` and `/api/total` are removed once no page uses them.

## Key rules

### Forecast
Satisfies [R17](requirements.md#r17-month-end-forecast).

`forecast = (everyday spending up to today ÷ days elapsed) × days in month + recurring bills this month + expenses dated later this month`

Recurring bills are counted once, whether they are logged or still due. "Average spend per day" on Smart Coach still includes them.

### Category budgets
Satisfies [R13](requirements.md#r13-monthly-limit), [R14](requirements.md#r14-category-budgets).

- The server adds up all six amounts and rejects a total above the limit. All six are saved in one transaction.
- Lowering the monthly limit below that total is also rejected.

### New month
Satisfies [R15](requirements.md#r15-new-month).

Runs before Overview, Budgets, Smart Coach or the report loads:
1. Stop if `month_setup` already has the current month.
2. Record the month as prepared.
3. Stop if Auto-Reset is off, there is no default target, or a budget already exists.
4. Create the budget. Copy category budgets from the previous month if their total fits. If not, save a notice for the student.

All steps share one transaction, so two open tabs cannot create it twice.

### Recurring
Satisfies [R22](requirements.md#r22-manage-recurring-items), [R23](requirements.md#r23-automatic-logging), [R24](requirements.md#r24-recurring-summary).

- Monthly and yearly due day = the smaller of `due_day` and the last day of that month.
- `RecurringJob` runs when the server starts and then every hour. For each Auto-Log item it logs every unlogged due date from `auto_log_from` to today.
- The `recurring_logs` row and the expense are saved together. The row stays if the expense is deleted, so it is never logged again.
- "Log now" logs the earliest unlogged due date in the current month. Dates before the item was created do not count.
- Turning Auto-Log on sets `auto_log_from` to today.
- Deleting an item removes its log rows. Its expenses keep `recurring_id`, so they still count as bills.

### Currency
Satisfies [R5](requirements.md#r5-display-currency). `money.js` multiplies NTD by `per_ntd` when drawing the page. No converted amount is ever sent to the server.

### Settings and data
Satisfies [R25](requirements.md#r25-alert-settings), [R26](requirements.md#r26-profile-and-password), [R27](requirements.md#r27-financial-preferences), [R29](requirements.md#r29-delete-all-records).

- Changing the password checks the current one, then deletes the user's other sessions.
- Deleting records needs the word DELETE typed in. It keeps the current month's `month_setup` row, so a budget does not reappear straight away.

### Export
Satisfies [R28](requirements.md#r28-export).

- CSV starts with a UTF-8 marker so Excel shows Chinese correctly. Text starting with `=`, `+`, `-` or `@` gets a leading apostrophe.
- "Download Monthly Report (PDF)" opens `report.html` and the browser's print window, where the student picks "Save as PDF".

### Categories
Satisfies [R4](requirements.md#r4-categories). The list stays in `FinanceStore.CATEGORIES`, and every store validates against it.

## Overview data
Satisfies [R7](requirements.md#r7-budget-cards), [R8](requirements.md#r8-weekly-expense-trend), [R9](requirements.md#r9-smart-coach-alerts). Overview and Smart Coach call the same calculators, so their figures always match.

## Testing

- Add JUnit 5, a test-only dependency.
- Calculator tests use fixed dates, including month ends and February 29.
- Store tests use a temporary database, set through a `spendr.db` system property.
- One upgrade test starts from a copy of the current database structure.
- Each page is checked by hand on a computer and at 375px wide.

## Choices

| Choice | Instead of | Why |
|---|---|---|
| One HTML file per section | One large page | Easier for two people to work on at once |
| Own SVG charts | A chart library | Works offline and is easy to explain in class |
| Browser print to PDF | A Java PDF library | No new dependency, and Chinese text works |
| Fixed-rule tips | An AI service | Free, works offline and explainable |
| Separate `settings` table | More columns on `users` | Keeps login data separate |
