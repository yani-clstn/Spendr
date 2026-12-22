# Spendr

**A web-based student expense tracker with budget forecasting and spending alerts, in NTD.**

Spendr helps students record their daily expenses, set a monthly budget, and understand where their money goes. A built-in **Smart Budget Coach** turns the expense records into simple guidance, such as how much is safe to spend today and whether the student is on track to overspend this month.

This is a school project for a Java class. It uses a **client-server** design: a browser client talks to a Java server, which stores data in a SQLite database.

> **Status:** work in progress. The core expense feature is the first thing being built; the budget and Smart Budget Coach features are planned. See the [Roadmap](#roadmap).

---

## Features

### Implemented
- Add an expense (date, category, description, amount) with server-side validation
- View the expense history, with an optional category filter
- See the total spending
- Delete an expense

### Planned
- **Dashboard** with monthly budget status, remaining budget, and progress bars
- **Monthly budget** management and per-category budgets
- **Smart Budget Coach**
    - **Safe-to-Spend:** `(budget - total spent) / days left in the month`
    - **Month-End Forecast:** `(total spent / days elapsed) * days in the month`, with a Green / Yellow / Red status
    - **No-Spend Streak:** consecutive days with no expenses
    - Optional: unusual-spending alert, auto-categorize by keyword, savings goal planner
- **Recurring expenses** (rent, subscriptions) with auto-logging
- **Settings** for profile, default currency, alert preferences, and data export
- Quick Add options: receipt scan (e-invoice QR code first, OCR as a fallback), screenshot import, pasted payment text, and CSV import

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
├── .gitignore
└── src/
    └── main/
        ├── java/
        │   └── Main.java           # Javalin server, API endpoints, database setup
        └── resources/
            └── public/
                └── index.html      # Frontend (served as static files)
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

On the first run, the server creates a local `expenses.db` file in the project folder. This file is listed in `.gitignore`, so each person gets their own database.

After changing Java code or HTML, stop the server and run it again so the changes load.

---

## API

| Method | Endpoint | Description | Status |
|---|---|---|---|
| GET | `/api/health` | Server health check | Done |
| POST | `/api/expenses` | Add an expense (returns 400 with an error message if invalid) | Done |
| GET | `/api/expenses?category=` | List expenses, optionally filtered by category | Done |
| GET | `/api/total` | Total of all expenses | Done |
| DELETE | `/api/expenses/{id}` | Delete an expense | Done |
| PUT | `/api/budget` | Set the monthly budget | Planned |
| GET | `/api/dashboard` | Totals, remaining budget, category summary, coach results | Planned |
| POST | `/api/goals` | Create or update a savings goal | Planned |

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

**expenses**

| Field | Type | Notes |
|---|---|---|
| id | INTEGER | Primary key, auto-increment |
| expense_date | TEXT | `YYYY-MM-DD` |
| category | TEXT | Food, Transportation, School, Shopping, Entertainment, Others |
| description | TEXT | |
| amount | REAL | Must be greater than 0 |

Planned tables: `budgets` (id, month, amount) and `savings_goals` (id, goal_name, target_amount, saved_amount, daily_saving).

---

## Roadmap

- [x] Project setup (Maven, Javalin, SQLite)
- [x] Add, list, filter, and delete expenses
- [ ] Monthly budget and remaining-budget display
- [ ] Safe-to-Spend and Month-End Forecast
- [ ] No-Spend Streak
- [ ] Spending by category
- [ ] Dashboard, Budgets, Smart Coach, Recurring, and Settings pages
- [ ] Receipt scanning and CSV import
- [ ] Edit expenses and monthly reports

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