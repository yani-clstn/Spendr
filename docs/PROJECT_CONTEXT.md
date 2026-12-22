# Spendr: Project Context (Handoff for Another AI)

Paste this whole file at the start of a new chat so the assistant can continue the project without re-asking basics.

---

## 1. Project summary

**Working title:** Spendr: A Web-Based Student Expense Tracker with Budget Forecasting and Spending Alerts in NTD
(The title is not final. Other candidate names discussed: ExpenSea, Budgy, Cent Sense, Barya Bay, Wallet Wave, Tipid Tide.)

A school project for a **Java class**. The professor requires:
- A **client-server** application (the report must cover both client and server)
- Graded on: client and server, reasonableness, implementation, level of detail, consistency between proposal and actual app
- A **15-minute proposal presentation** (final presentation may be 20 minutes, with extra time for a live demo)
- Proposal contents: project title, introduction, objectives, features, pseudocode, flowchart, client-server architecture, database design

**Team:** 2 members (beginners in the stack).
- Member 1: frontend (HTML, CSS, JavaScript)
- Member 2: backend (Java server, SQLite, SQL, API, smart calculations)

**Currency:** NTD (New Taiwan Dollar). Receipts the app may read are mostly in Traditional Chinese (Mandarin).

**UI theme:** dominant **blue**.
- Deep navy `#0B2A5B` (headers, text)
- Ocean blue `#1E6FD9` (buttons, highlights)
- Sky blue `#8EC5FF` (cards, accents)
- Soft white `#F4F9FF` (page background)

---

## 2. Tech stack (decided)

| Layer | Technology |
|---|---|
| Frontend (client) | HTML, CSS, JavaScript (plain, no framework), served as static files by the Java server |
| Backend (server) | Java 17, **Javalin 6.7.0** (lightweight web server) |
| Database | **SQLite** via `sqlite-jdbc` |
| JSON | Jackson (`jackson-databind`), used by Javalin |
| Build | **Maven** |
| IDE | **IntelliJ IDEA 2025.3** (user is new to it) |
| JDK | **Temurin 17** (chosen deliberately instead of JDK 25 for library compatibility) |
| Version control | Git + GitHub (repo: `https://github.com/yani-clstn/Spendr`) |

Architecture flow: Browser (fetch, JSON) → HTTP request → Java/Javalin server → SQL → SQLite → response → Browser.

---

## 3. Planned features

### Core features
1. **Dashboard:** total expenses, monthly budget, remaining budget, budget progress bar
2. **Monthly budget management:** set/update budget, remaining balance, detect overspending
3. **Add expense:** fields date, category, description, amount, with validation (no empty fields, amount > 0, valid date)
4. **Expense history:** table, filter by category, delete
5. **Spending by category:** totals per category with horizontal progress bars
6. **Delete expense:** also recalculates totals

Categories: Food, Transportation, School, Shopping, Entertainment, Others.

### Smart Budget Coach (the "twist", computed on the Java server)
Inspired by the SM-2 spaced repetition algorithm used in the team's other project (QuizHero): simple, explainable formulas turn records into guidance.

| Feature | Algorithm |
|---|---|
| Safe-to-Spend Daily Allowance | (Budget − Total spent) / Days left in month, counting today. Not shown for past months |
| Month-End Forecast | (Spent up to today / Days elapsed) × Days in month + expenses already dated later in the month |
| Unusual Spending Alert | Flag amount > category mean + 2 standard deviations (needs at least 5 records in that category) |
| Auto-Categorize | Keyword matching on description (e.g., "milk tea" → Food, "bus" → Transportation) |
| No-Spend Streak | Days since the last expense, including expenses from earlier months |
| Savings Goal Planner | (Goal − Saved) / Daily saving = days to reach goal |

**Core scope:** Safe-to-Spend, Month-End Forecast, No-Spend Streak. The other three are optional if time allows.

Forecast status colors:
- Green: projected total below 90% of budget
- Yellow: projected total 90% to 100% of budget
- Red: projected total exceeds budget (show the overspend amount)

### Input methods (planned, "Quick Add")
All methods end at the same **editable confirm screen**, then one save endpoint.
1. Manual entry (core)
2. **Receipt scan:** Taiwan e-invoice QR code first (ZXing, free; the left QR contains date and total, amount is hexadecimal, verify the official spec before coding), then OCR fallback
3. Screenshot of a payment confirmation (same pipeline)
4. Paste a payment notification text (regex extraction)
5. CSV or statement import

Free OCR options discussed: **PaddleOCR** (best free option for Chinese, Python service), **Tesseract** with `chi_tra` (Tess4J, easier in Java), Google Cloud Vision (first 1,000 units per month free, requires billing account). Accuracy on real receipts should be tested with 10 to 20 samples.

**Not feasible:** direct card or e-wallet connection. Taiwan's Ministry of Finance e-invoice API exists, but applicants must be a business, organization, or government agency and meet an information security standard (ISO 27001). Present it as future work. A reference number field can be added only for duplicate detection and matching imported rows, since a reference number alone cannot fetch transaction details.

### Other optional features
Edit expense, monthly reports, charts, search, login/registration, CSV export.

---

## 4. Database design (SQLite, file `expenses.db`)

**users**: id, name, email (unique), password_hash, salt, created_at, is_guest (0 or 1). Passwords are stored as salted PBKDF2 hashes.

**sessions**: token_hash (PK), user_id, expires_at (Unix seconds). The browser holds the random token in an HttpOnly cookie; the database stores only its SHA-256 hash.

**expenses**
| Field | Type | Notes |
|---|---|---|
| id | INTEGER PK AUTOINCREMENT | |
| expense_date | TEXT | YYYY-MM-DD |
| category | TEXT | one of the six categories |
| description | TEXT | |
| amount | REAL | rounded to 2 decimals |
| user_id | INTEGER | owner, references users(id) |

Planned additions: `source` (manual, receipt, screenshot, paste, import) and `reference_no` columns.

**budgets**: id, month (TEXT, YYYY-MM), amount (REAL), user_id. One budget per user per month.

Older `expenses.db` files are upgraded when the server starts. Records from before accounts were separated go to the oldest account, or to the first account created if there is none.

**savings_goals** (planned): id, goal_name, target_amount, saved_amount, daily_saving

---

## 5. API (current and planned)

Every error is returned as `{error}`. All expense, budget, total, and dashboard endpoints need a session (401 without one) and only use that user's records.

| Method | Endpoint | Status |
|---|---|---|
| GET | `/api/health` | done |
| POST | `/api/auth/signup` | done (signs in; a guest keeps their records) |
| POST | `/api/auth/login` | done (`remember: true` keeps the session for 30 days) |
| POST | `/api/auth/guest` | done (starts a separate guest session) |
| POST | `/api/auth/logout` | done |
| GET | `/api/auth/me` | done (the signed-in user) |
| POST | `/api/expenses` | done |
| GET | `/api/expenses?category=` | done |
| DELETE | `/api/expenses/{id}` | done |
| GET | `/api/total` | done |
| GET, PUT | `/api/budget` | done |
| GET | `/api/dashboard?month=` | done (totals, budget, category summary, coach results) |
| POST | `/api/goals` | planned |
| GET | `/api/suggest-category?text=` | planned |
| POST | `/api/receipts/scan`, `/api/import` | planned |

---

## 6. Current project state

**Environment:** Windows, IntelliJ IDEA 2025.3.1.1, Temurin 17, Maven.

**Project folder:** `C:\Users\<user>\IdeaProjects\Spendr`

**`pom.xml`:** groupId `spendr`, artifactId `spendr`, version `1.0-SNAPSHOT`, `maven.compiler.source` and `target` = 17, UTF-8. Dependencies:
- `io.javalin:javalin:6.7.0`
- `org.slf4j:slf4j-simple:2.0.16`
- `com.fasterxml.jackson.core:jackson-databind:2.17.2`
- `org.xerial:sqlite-jdbc:3.46.1.3`

(IntelliJ shows yellow vulnerability warnings for some transitive versions. They are not blocking. Consider upgrading versions later.)

**Files:**
- `src/main/java/Main.java`: Javalin server, routes, and error handling
- `src/main/java/Database.java`: connection, tables, and upgrade of older databases
- `src/main/java/AuthStore.java`: signup, login, and guest users
- `src/main/java/SessionStore.java`: session tokens
- `src/main/java/FinanceStore.java`: expenses, budgets, and category totals
- `src/main/java/BudgetCoach.java`: Safe-to-Spend, Month-End Forecast, and No-Spend Streak
- `src/main/java/Money.java`: amount rounding and validation
- `src/main/resources/public/`: `index.html` (dashboard), `login.html`, `signup.html`, `guest.html`, `auth.css`, and `api.js` (shared request helper)
- `.gitignore` includes `.idea/`, `target/`, `*.db`

**Done:** core features 1 to 6 in section 3, the three core Budget Coach features, accounts, and Guest Mode.

### Git state
- Local branch renamed from `master` to **`main`**, pushed to `origin` over **HTTPS** (`https://github.com/yani-clstn/Spendr.git`). An earlier SSH remote failed with "Permission denied (publickey)", which was fixed by switching the remote URL to HTTPS.
- Remaining GitHub to-dos: change the default branch from `master` to `main` in Settings, delete the old remote `master`, make the repository **private** (it was created public), and invite the groupmate as a collaborator.
- Suggested workflow: separate branches for frontend and backend, merge through pull requests, pull before starting work, never commit secrets or `expenses.db`.

---

## 7. Next steps (suggested order)

1. Optional coach features: unusual-spending alert, auto-categorize, savings goal.
2. Receipt scanning (QR first, OCR fallback) and CSV/paste import, all through a confirm screen.
3. Update the proposal document and slides to match what was actually built (the professor grades consistency).

---

## 8. Notes for the assistant

- The user is a student and new to IntelliJ. Give step-by-step instructions and explain errors.
- Keep scope realistic for a 2-person class project.
- Prefer free tools only.
- Never store card numbers or credentials. Treat any "connect e-wallet" feature as a clearly labeled simulation or future work.
- Check library versions and pricing if relevant, since they change over time.
- Documents produced so far: a Word proposal (blue theme, name left blank, includes pseudocode, flowchart, architecture, database design, work division) and slide content for a 15-minute presentation.