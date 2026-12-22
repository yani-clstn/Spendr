# Spendr

**A web-based student expense tracker with budget forecasting and spending alerts, in NTD.**

Spendr helps students record their daily expenses, set a monthly budget, and understand where their money goes. A built-in **Smart Budget Coach** turns the expense records into simple guidance, such as how much is safe to spend today and whether the student is on track to overspend this month.

This is a school project for a Java class. It uses a **client-server** design: a browser client talks to a Java server, which stores data in a SQLite database.

> **Status:** the six sections below are built. See the [Roadmap](#roadmap) for what is left.

---

## Features

- **Accounts:** sign up, sign in, and Guest Mode. Each student sees only their own records.
- **Overview:** budget status, forecast, safe-to-spend, no-spend streak, weekly graph, and alerts for any month
- **Expenses:** add, edit, delete, search, and filter, with totals and the top category
- **Budgets:** a monthly limit and optional budgets for each category
- **Smart Coach**
    - **Safe-to-Spend:** `(budget - total spent) / days left in the month`, counting today
    - **Month-End Forecast:** `(everyday spending up to today / days elapsed) * days in the month + recurring bills this month + expenses dated later this month`, with a Green / Yellow / Red status
    - **No-Spend Streak:** consecutive days with no expenses, with a personal best
    - Spending velocity, weekly peak, and a tip for each category
- **Recurring:** monthly, weekly, and yearly bills that can be logged automatically
- **Settings:** profile, password, display currency, default budget, alerts, CSV export, monthly report (PDF), and deleting all records

---

## Tech Stack

| Layer | Technology |
|---|---|
| Frontend (client) | HTML, CSS, JavaScript |
| Backend (server) | Java 17, [Javalin](https://javalin.io/) 6 |
| Database | SQLite (via `sqlite-jdbc`) |
| JSON | Jackson |
| Build tool | Maven |

**How it works:** Browser → HTTP request (JSON) → Java server → SQL → SQLite → response → Browser

---

## Project Structure

```
Spendr/
├── pom.xml                         # Maven build and dependencies
├── docs/                           # This file and the project context
├── specs/redesign/                 # Requirements, design, and tasks
└── src/
    ├── main/java/
    │   ├── Main.java               # Starts the server
    │   ├── *Routes.java            # API endpoints, one class per section
    │   ├── *Store.java             # SQL for users, expenses, budgets, recurring items, and settings
    │   ├── Database.java           # Connection, tables, and upgrades
    │   ├── BudgetCoach.java        # Safe-to-spend and forecast
    │   ├── SpendingStats.java      # Streaks, velocity, weekly peak, and trend
    │   ├── InsightWriter.java      # Tips and alerts
    │   ├── DueDates.java           # When recurring items fall due
    │   └── RecurringJob.java       # Logs due bills
    ├── main/resources/public/      # Pages, styles, and scripts
    └── test/java/                  # Automated tests
```

---

## Getting Started

### Prerequisites
- **JDK 17** (for example, Eclipse Temurin 17)
- **Maven** (bundled with IntelliJ IDEA)
- **IntelliJ IDEA** (recommended; any Java IDE works)
- Git

### Run the project
1. Clone the repository:
   ```bash
   git clone https://github.com/yani-clstn/Spendr.git
   ```
2. Open the project folder in IntelliJ IDEA.
3. Let IntelliJ load the Maven dependencies. If you see red errors, click the Maven **Reload** button.
4. Make sure the project JDK is set to 17 (File → Project Structure → Project).
5. Open `src/main/java/Main.java` and run the `main` method.
6. Open **http://localhost:7070** in your browser.

In VS Code, install the Extension Pack for Java, open the project folder, and click **Run** above `main` in `Main.java`.

On the first run, the server creates a local `expenses.db` file in the project folder. This file is listed in `.gitignore`, so each person gets their own database.

An older `expenses.db` is upgraded automatically when the server starts. Back it up first.

To run the tests:
```bash
mvn test
```

After changing Java code or HTML, stop the server and run it again so the changes load.

---

## API

All endpoints except health and sign-in need a session. Errors are returned as `{ "error": "..." }`.

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/health` | Server health check |
| POST | `/api/auth/signup`, `/login`, `/guest`, `/logout` | Accounts and Guest Mode |
| GET | `/api/auth/me` | The signed-in student |
| GET | `/api/overview?month=` | Overview figures, weekly trend, and alerts |
| GET | `/api/coach?month=` | Smart Coach figures and tips |
| GET | `/api/expenses?q=&category=&range=` | Matching expenses and their summary |
| POST, PUT, DELETE | `/api/expenses`, `/api/expenses/{id}` | Add, edit, or delete an expense |
| GET | `/api/expenses/export` | CSV download |
| GET, PUT | `/api/budget` | Monthly limit and category spending |
| PUT | `/api/budget/categories` | Category budgets |
| GET, POST | `/api/recurring` | List or add recurring items |
| PUT, DELETE | `/api/recurring/{id}` | Edit or delete a recurring item |
| POST | `/api/recurring/{id}/log` | Log a bill now |
| GET, PUT | `/api/settings/profile`, `/preferences`, `/alerts` | Settings |
| PUT | `/api/settings/password` | Change the password |
| DELETE | `/api/settings/records` | Delete all records |
| GET | `/api/rates` | Display currency rates |
| GET | `/api/report?month=` | Monthly report data |

**Example request**

```http
POST /api/expenses
Content-Type: application/json

{
  "expenseDate": "2026-12-05",
  "category": "Food",
  "description": "Lunch",
  "amount": 120
}
```

---

## Database

SQLite database file: `expenses.db`

| Table | Holds |
|---|---|
| `users` | Name, email, and salted password hash |
| `sessions` | Hashed sign-in tokens and when they expire |
| `settings` | Profile details, preferences, and alert rules |
| `expenses` | Date, time, category, description, amount, and owner |
| `budgets` | One monthly limit per student and month |
| `category_budgets` | Optional limits per category and month |
| `month_setup` | Which months were prepared by Auto-Reset |
| `recurring_items` | Regular bills and their schedule |
| `recurring_logs` | Due dates that were already logged |
| `currency_rates` | Approximate display rates |

Amounts are always stored in NTD. To update the rates, change the numbers and the date together in `saveCurrencyRates` in `Database.java`.

---|---|---|
| id | INTEGER | Primary key, auto-increment |
| expense_date | TEXT | `YYYY-MM-DD` |
| category | TEXT | Food, Transportation, School, Shopping, Entertainment, Others |
| description | TEXT | |
| amount | REAL | Must be greater than 0 |

Planned tables: `budgets` (id, month, amount) and `savings_goals` (id, goal_name, target_amount, saved_amount, daily_saving).

---

## Roadmap

- [x] Accounts and Guest Mode
- [x] Overview, Expenses, Budgets, Smart Coach, Recurring, and Settings
- [x] CSV export and monthly report
- [ ] Password recovery
- [ ] Live exchange rates
- [ ] Weekly summary by email
- [ ] Receipt scanning and CSV import

---

## Team

| Role | 
|---|
| Frontend (HTML, CSS, JavaScript) |
| Backend (Java, SQLite, API) | 

---

## Notes

- All amounts are in **NTD (NT$)** by default.
- Do not commit `expenses.db`, the `.idea/` folder, the `target/` folder, or any API keys.
- Work on separate branches and merge through pull requests. Pull before you start working.