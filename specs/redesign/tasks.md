# Spendr redesign: tasks

Status: approved on 2026-12-22.
Follows the [design](design.md) and meets the [requirements](requirements.md).

**B** is backend work and **F** is frontend work, matching the team's roles. Do the tasks in order. Within a phase, the frontend can start once the backend's JSON format is agreed. The app must run after every task.

## Phase 1: Foundation

The app works as before, with tests, the new database structure and the shared layout.

- [x] **T1 (B):** Bring the latest `main` into `feature/redesign`. Add JUnit 5 and the `spendr.db` system property, with one passing test. Satisfies [R3](requirements.md#r3-keep-existing-data).
  - Done when: `mvn test` passes and tests never touch `expenses.db`.
- [x] **T2 (B):** Add the new tables and columns to `Database.java`, with an upgrade test that starts from today's structure. Satisfies [R3](requirements.md#r3-keep-existing-data), [R4](requirements.md#r4-categories).
  - Done when: Counts and totals match after the upgrade, a forced failure changes nothing, and starting twice is safe.
- [x] **T3 (B):** Split `Main` into one routes class per section, without changing behaviour. Satisfies [R2](requirements.md#r2-real-private-data), [R6](requirements.md#r6-clear-errors).
  - Done when: The current dashboard still works, and signed-out requests get 401.
- [x] **T4 (F):** Create `app.css` and `layout.js`, and move the current dashboard into the new layout. The other five pages open with a heading only. Satisfies [R1](requirements.md#r1-shared-layout).
  - Done when: All six links work, the current one is highlighted, Sign Out works, and nothing scrolls sideways at 375px.

## Phase 2: Expenses

Students can manage their full expense history.

- [x] **T5 (B):** Save the time with each new expense. Add editing. Satisfies [R10](requirements.md#r10-add-an-expense), [R11](requirements.md#r11-edit-and-delete-an-expense), [R2](requirements.md#r2-real-private-data).
  - Done when: Tests cover validation, keeping the original time, and refusing to edit another student's expense.
- [x] **T6 (B):** Add search, category and date filters, and the summary to `GET /api/expenses`. Update the current dashboard to read the new format. Satisfies [R12](requirements.md#r12-search-filter-and-summary).
  - Done when: Tests cover combined filters, an empty result, and Top Category.
- [x] **T7 (F):** Build `expenses.html`: add form, filters, summary, history table, edit, and delete with confirmation. Satisfies [R10](requirements.md#r10-add-an-expense), [R11](requirements.md#r11-edit-and-delete-an-expense), [R12](requirements.md#r12-search-filter-and-summary), [R6](requirements.md#r6-clear-errors).
  - Done when: Figures update after every change, and cancelling a delete changes nothing.

## Phase 3: Budgets

Students can plan by month and by category.

- [x] **T8 (B):** Create `BudgetStore` with the monthly limit and category budgets. Satisfies [R13](requirements.md#r13-monthly-limit), [R14](requirements.md#r14-category-budgets), [R2](requirements.md#r2-real-private-data).
  - Done when: Tests cover a total above, equal to and below the limit, and lowering the limit too far.
- [x] **T9 (B):** Create `SettingsStore` with preferences, then add new-month setup. Satisfies [R15](requirements.md#r15-new-month), [R27](requirements.md#r27-financial-preferences).
  - Done when: Tests cover Auto-Reset on and off, no default target, copied budgets that do not fit, and two requests at once.
- [x] **T10 (F):** Build `budgets.html`: limit form, four figures, donut, category rows and the category budget editor. Satisfies [R13](requirements.md#r13-monthly-limit), [R14](requirements.md#r14-category-budgets), [R15](requirements.md#r15-new-month).
  - Done when: Bars change colour at 80% and 90%, Unallocated is right, and the new-month notice appears.

## Phase 4: Smart Coach and Overview

The main calculations and the landing page are finished.

- [x] **T11 (B):** Add pacing to `BudgetCoach`. Create `SpendingStats` for velocity, streaks, weekday peak and weekly trend. Satisfies [R8](requirements.md#r8-weekly-expense-trend), [R16](requirements.md#r16-safe-to-spend), [R17](requirements.md#r17-month-end-forecast), [R18](requirements.md#r18-spending-velocity), [R19](requirements.md#r19-no-spend-streak), [R20](requirements.md#r20-weekly-peak).
  - Done when: Fixed-date tests cover month ends, later-dated expenses and too little data.
- [x] **T12 (B):** Create `InsightWriter` for tips and alerts. Add `/api/coach` and `/api/overview`. Satisfies [R7](requirements.md#r7-budget-cards), [R9](requirements.md#r9-smart-coach-alerts), [R21](requirements.md#r21-category-insights).
  - Done when: Tests cover each tip type, 80%, 90%, and disabled alerts. Both endpoints give the same forecast.
- [x] **T13 (F):** Build `coach.html`. Satisfies [R16](requirements.md#r16-safe-to-spend), [R17](requirements.md#r17-month-end-forecast), [R18](requirements.md#r18-spending-velocity), [R19](requirements.md#r19-no-spend-streak), [R20](requirements.md#r20-weekly-peak), [R21](requirements.md#r21-category-insights).
  - Done when: Every card has a sensible empty state, and each category opens to show its tip.
- [x] **T14 (F):** Build the new Overview in `index.html`, with the month selector and the SVG weekly graph. Remove the old dashboard code, `/api/dashboard` and `/api/total`. Satisfies [R7](requirements.md#r7-budget-cards), [R8](requirements.md#r8-weekly-expense-trend), [R9](requirements.md#r9-smart-coach-alerts).
  - Done when: The graph works by mouse, touch and keyboard, and a month without a budget shows the prompt.

## Phase 5: Recurring

Regular bills are tracked and logged.

- [x] **T15 (B):** Create `DueDates` and `RecurringStore` with Monthly and Weekly items. Satisfies [R22](requirements.md#r22-manage-recurring-items), [R24](requirements.md#r24-recurring-summary), [R2](requirements.md#r2-real-private-data).
  - Done when: Tests cover the 31st in April and February, weekly items, and the three summary figures.
- [x] **T16 (B):** Create `RecurringJob` and Log now. Satisfies [R23](requirements.md#r23-automatic-logging).
  - Done when: Tests cover missed days, restarts, no double logging, and a deleted logged expense.
- [x] **T17 (F):** Build `recurring.html`: form, filters, summary cards, table, Auto-Log switch and Log now. Satisfies [R22](requirements.md#r22-manage-recurring-items), [R23](requirements.md#r23-automatic-logging), [R24](requirements.md#r24-recurring-summary).
  - Done when: Due Date changes with the frequency, and logged bills appear in Expenses.
- [x] **T18 (B + F):** Optional: add Yearly items. Satisfies [R22](requirements.md#r22-manage-recurring-items).
  - Done when: Tests cover February 29. Skip this task if time is short.

## Phase 6: Settings and currency

Students control their account, alerts and display.

- [x] **T19 (B):** Add profile, password, alert and delete-records endpoints. Satisfies [R25](requirements.md#r25-alert-settings), [R26](requirements.md#r26-profile-and-password), [R29](requirements.md#r29-delete-all-records), [R2](requirements.md#r2-real-private-data).
  - Done when: Tests cover a used email, a wrong password, other devices being signed out, and other students' records being untouched.
- [x] **T20 (F):** Build `settings.html`: profile, preferences, alerts and delete records. Satisfies [R25](requirements.md#r25-alert-settings), [R26](requirements.md#r26-profile-and-password), [R27](requirements.md#r27-financial-preferences), [R29](requirements.md#r29-delete-all-records).
  - Done when: Every card saves and reloads correctly, guests see Save as Account, and Weekly Summary shows Coming later.
- [x] **T21 (B + F):** Add exchange rates, `money.js` and the currency bars. Needs the team's rates. Satisfies [R5](requirements.md#r5-display-currency).
  - Done when: Switching currency changes the display only, and the rates label shows their date.
- [x] **T22 (B + F):** Add the CSV export, `report.html` and the print button. Satisfies [R28](requirements.md#r28-export).
  - Done when: Chinese text opens correctly in Excel, risky text is made safe, and the report prints on A4.

## Phase 7: Finish

The app and its documents agree.

- [x] **T23 (B + F):** Check every requirement on a computer and at 375px, using a new database and an upgraded one. Fix what fails. Satisfies [R1](requirements.md#r1-shared-layout), [R2](requirements.md#r2-real-private-data), [R3](requirements.md#r3-keep-existing-data), [R4](requirements.md#r4-categories), [R6](requirements.md#r6-clear-errors).
  - Done when: Every box in the requirements is ticked or explained.
- [x] **T24 (B + F):** Update `docs/README.md`, `docs/PROJECT_CONTEXT.md`, and the proposal's forecast formula. Satisfies [R17](requirements.md#r17-month-end-forecast).
  - Done when: The documents describe the finished app.
- [x] **T25 (F):** Optional: add the static How It Works page. Satisfies [R16](requirements.md#r16-safe-to-spend), [R17](requirements.md#r17-month-end-forecast), [R19](requirements.md#r19-no-spend-streak).
  - Done when: The formulas match the app.

## Pull requests

Open one pull request per phase, so each is small enough to review. Back up `expenses.db` before running phase 1, because it upgrades the database.
