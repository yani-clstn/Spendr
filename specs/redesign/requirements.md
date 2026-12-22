# Spendr redesign: requirements

Status: approved on 2026-12-22.
Sources: `SPENDR_doc.docx` and the creator's answers to seven questions.

Items marked **(Q1)** to **(Q5)** follow a decision in [index.md](index.md#decisions). Items marked **(assumed)** fill a small gap in the document.

## General

### R1: Shared layout
As a student, I want the same navigation on every page, so that I can move around easily.
WHEN a signed-in student opens any section, THE SYSTEM SHALL show the sidebar and top bar with the current section highlighted.
Acceptance criteria:
- [x] The sidebar shows the student's name, "Student Account", the six sections (Overview, Expenses, Budgets, Smart Coach, Recurring, Settings) and Sign Out.
- [x] The top bar shows the Spendr logo. Overview also has a month selector.
- [x] Pages use the blue/teal theme and fit a 375px phone screen without the page scrolling sideways.
- [x] A signed-out visitor is sent to the sign-in page.

### R2: Real, private data
As a student, I want every figure to come from my own records, so that I can trust it.
WHEN any figure is shown, THE SYSTEM SHALL calculate it on the server from that student's stored records.
Acceptance criteria:
- [x] No sample figures from the screenshots appear in the app.
- [x] One student cannot read, edit or delete another student's expenses, budgets, recurring items or settings.
- [x] Adding, editing or deleting an expense changes Overview, Budgets and Smart Coach.
- [x] A new account shows a clear empty state in every section.

### R3: Keep existing data
As an existing user, I want my records to survive the update, so that I lose nothing.
WHEN the new version first starts with an older `expenses.db`, THE SYSTEM SHALL upgrade it without losing accounts, expenses or budgets.
Acceptance criteria:
- [x] Record counts and totals match before and after the upgrade.
- [x] Older expenses, which have no recorded time, show "—" as their time.
- [x] If the upgrade fails, the old database is unchanged.

### R4: Categories
As a student, I want the same categories everywhere, so that totals match.
WHEN a category is chosen or shown, THE SYSTEM SHALL use only Food, Transportation, School, Shopping, Entertainment and Others.
Acceptance criteria:
- [x] Expenses, Budgets, Smart Coach and Recurring use these exact names.
- [x] The server rejects any other category.

### R5: Display currency
As a student, I want to see amounts in another currency, so that I can understand their value.
WHEN a display currency is chosen, THE SYSTEM SHALL convert amounts for display only and keep every stored amount in NTD.
Acceptance criteria:
- [x] NTD, PHP, USD and EUR are supported, using fixed rates stored in the database.
- [x] Converted amounts carry the label "approximate rates, last updated [date]".
- [x] Changing currency never changes a stored amount.
- [x] Amounts are always entered in NTD.
- [x] Expenses and Recurring have "Select Currency", a swap button and "Convert to". The first sets the main amount shown and the second adds a smaller converted amount. **(assumed)**

### R6: Clear errors
As a student, I want to know when something fails, so that I can fix it.
WHEN a request fails or input is invalid, THE SYSTEM SHALL show a message and leave saved data unchanged.
Acceptance criteria:
- [x] Empty fields, amounts of 0 or less, and invalid dates are rejected by the server as well as the page.
- [x] An unreachable server shows a message instead of failing silently.

## Overview

### R7: Budget cards
As a student, I want this month's status at a glance, so that I know where I stand.
WHEN Overview opens, THE SYSTEM SHALL show Monthly Budget Status, Smart Budget Coach, Safe to Spend, Month Spent, Remaining and No-Spend Streak for the selected month.
Acceptance criteria:
- [x] Monthly Budget Status shows the month, a progress bar, spent out of limit, and days remaining counting today.
- [x] Smart Budget Coach shows the forecast, pacing percentage and Green/Yellow/Red status from [R17](#r17-month-end-forecast).
- [x] No-Spend Streak shows the current streak and personal best from [R19](#r19-no-spend-streak).
- [x] With no budget set, forecast and safe-to-spend show a prompt to set one instead of numbers.

### R8: Weekly expense trend
As a student, I want to see this week's spending by day, so that I notice patterns.
WHEN Overview opens, THE SYSTEM SHALL show a graph of daily spending from Sunday to Saturday.
Acceptance criteria:
- [x] It covers the current week. For another month, it covers that month's last week. **(assumed)**
- [x] Hovering, tapping or focusing a day shows its amount.
- [x] The graph resizes to fit a phone.

### R9: Smart Coach alerts
As a student, I want warnings on Overview, so that I can act early.
WHEN an enabled alert rule from [R25](#r25-alert-settings) is met, THE SYSTEM SHALL list the alert on Overview.
Acceptance criteria:
- [x] Category alerts appear at 80% and 90% of a category budget and name the category, percentage and amount.
- [x] An overall alert appears at the threshold chosen in Settings.
- [x] Streak messages appear at 3 and 5 days.
- [x] A disabled rule shows no alert, and with no alerts the card says so.

## Expenses

### R10: Add an expense
As a student, I want to log an expense quickly, so that my records stay current.
WHEN valid details are submitted, THE SYSTEM SHALL save the expense with the current time and refresh the page's figures.
Acceptance criteria:
- [x] Date defaults to today in the student's local time.
- [x] Date, category, description and amount are required.

### R11: Edit and delete an expense
As a student, I want to correct mistakes, so that totals are right.
WHEN an expense is edited or its deletion is confirmed, THE SYSTEM SHALL save the change and update all totals.
Acceptance criteria:
- [x] Editing follows the same validation as adding and keeps the original time.
- [x] Deleting asks for confirmation. Cancelling changes nothing.

### R12: Search, filter and summary
As a student, I want to find past expenses, so that I can review them.
WHEN a search or filter is applied, THE SYSTEM SHALL show only matching expenses, newest first, and summarise them.
Acceptance criteria:
- [x] Search matches the description. Category and date filters work together with it.
- [x] Date choices are all dates, this week, this month and last month. **(assumed)**
- [x] Total Expenses, Total Transactions and Top Category cover only the expenses shown.
- [x] Refresh reloads the list. No matches shows a message.

## Budgets

### R13: Monthly limit
As a student, I want a monthly limit, so that I can control spending.
WHEN a limit is saved for a month, THE SYSTEM SHALL store it for that month and update the page.
Acceptance criteria:
- [x] Limit, spent, remaining and remaining days are shown.
- [x] The donut percentage equals spent ÷ limit, and overspending is clearly marked.
- [x] A limit lower than the total of that month's category budgets is rejected with an explanation. **(assumed)**

### R14: Category budgets
As a student, I want optional limits per category, so that I can plan in detail.
WHEN category budgets are saved, THE SYSTEM SHALL accept them only if their total is within the monthly limit.
Acceptance criteria:
- [x] An edit button opens one amount input for each of the six categories, with Save.
- [x] Any input can be left empty. A total above the limit shows an error and saves nothing.
- [x] The difference is shown as "Unallocated".
- [x] A category without a budget shows its spending but no progress bar.
- [x] Bars change colour at 80% and again at 90%.
- [x] A monthly limit must be set first. **(assumed)**

### R15: New month
As a student, I want a new month prepared for me, so that I don't repeat setup.
WHEN a student first uses the app in a new month and Auto-Reset is on, THE SYSTEM SHALL create that month's budget from the Default Monthly Target Budget and copy the previous month's category budgets.
Acceptance criteria:
- [x] An existing budget for the month is never overwritten.
- [x] When Auto-Reset is off, nothing is created or copied and the month shows "No budget set".
- [x] With no default target, no budget is created. **(assumed)**
- [x] If the copied category budgets would exceed the new limit, they are not copied and the student is told why. **(Q2)**

## Smart Coach

### R16: Safe to spend
As a student, I want a daily amount, so that I stay within budget.
WHEN the month has a budget, THE SYSTEM SHALL show (budget − total spent) ÷ days left, counting today.
Acceptance criteria:
- [x] The breakdown line shows the figures used.
- [x] An overspent month shows NT$ 0. A past month shows no daily amount.

### R17: Month-end forecast
As a student, I want to know where I will end up, so that I can adjust.
WHEN the month has a budget, THE SYSTEM SHALL show the forecast, limit, progress bar, pacing line and status.
Acceptance criteria:
- [x] The daily pace uses only everyday expenses dated today or earlier.
- [x] Each recurring bill this month counts once, logged or still due. It does not affect the daily pace.
- [x] Expenses already dated later in the month are added once, on top of the pace. **(Q1)**
- [x] Pacing is (limit − forecast) ÷ limit, shown as "under" or "over".
- [x] Green is below 90%, Yellow is 90% to 100%, and Red is above 100%. Overview shows the same result.

### R18: Spending velocity
As a student, I want to know if I am speeding up, so that I can slow down.
WHEN Smart Coach opens, THE SYSTEM SHALL show average daily spending this month compared with safe-to-spend.
Acceptance criteria:
- [x] A note compares the last 7 days with the 7 days before. **(assumed)**
- [x] With less than 14 days of history, the note says there is not enough data. **(assumed)**

### R19: No-spend streak
As a student, I want to track no-spend days, so that I stay motivated.
WHEN Smart Coach opens, THE SYSTEM SHALL show the current streak, personal best, and days needed to tie or beat it.
Acceptance criteria:
- [x] Streaks continue across months and start from the first logged expense.
- [x] The personal best includes the current streak.
- [x] A logged recurring expense ends a streak like any other expense. **(assumed)**

### R20: Weekly peak
As a student, I want to know my most expensive weekday, so that I can plan for it.
WHEN there is enough data, THE SYSTEM SHALL show the weekday with the highest average spending.
Acceptance criteria:
- [x] It uses the last 8 weeks and counts days with no spending as zero. **(assumed)**
- [x] With less than 2 weeks of data, it says there is not enough data. **(assumed)**

### R21: Category insights
As a student, I want tips for each category, so that I know what to change.
WHEN a category is opened, THE SYSTEM SHALL show a short tip based on its spending and budget.
Acceptance criteria:
- [x] Tips differ for no spending, no budget, on track, near the limit and over the limit.
- [x] Tips come from fixed rules on the server and include the student's own figures.

## Recurring

### R22: Manage recurring items
As a student, I want to list regular bills, so that I don't forget them.
WHEN valid details are submitted, THE SYSTEM SHALL save the item with name, category, amount, frequency, due date and Auto-Log setting.
Acceptance criteria:
- [x] Category is required. Frequency is Monthly (default), Weekly or Yearly.
- [x] Due Date asks for a day of the month, a weekday or a date, depending on frequency.
- [x] A due day missing from a month falls on that month's last day, including Feb 29 for yearly items.
- [x] Items can be edited, and deleted after confirmation. Expenses already logged stay unchanged.
- [x] Search, category and date filters and refresh work as in [R12](#r12-search-filter-and-summary).
- [x] Yearly is built last and can be dropped if time is short.

### R23: Automatic logging
As a student, I want bills logged for me, so that totals include them.
WHEN an Auto-Log item becomes due, THE SYSTEM SHALL add one expense dated on the due date.
Acceptance criteria:
- [x] Bills missed while the server was off are logged when it next starts.
- [x] A due date is never logged twice, even after a restart or after the expense is deleted.
- [x] Nothing is logged for dates before the item was created or Auto-Log was turned on. **(assumed)**
- [x] When Auto-Log is off, the student can log the bill with a "Log now" button. **(Q3)**

### R24: Recurring summary
As a student, I want to see what is still due, so that I keep money aside.
WHEN Recurring opens, THE SYSTEM SHALL show Total Monthly Fixed Costs, Paid / Logged This Month and Upcoming Due Soon.
Acceptance criteria:
- [x] Totals count each due date in the current month, so a weekly item may count 4 or 5 times and a yearly item only in its month. **(assumed)**
- [x] The table shows each item's status as "Logged" or "Upcoming".

## Settings

### R25: Alert settings
As a student, I want to choose my alerts, so that I only see useful ones.
WHEN alert rules are saved, THE SYSTEM SHALL store them and apply them to [R9](#r9-smart-coach-alerts).
Acceptance criteria:
- [x] Daily reminder, overspend warning, streak milestones and auto-log reminder are on by default.
- [x] All alerts appear inside the app. An auto-log reminder appears the day before a bill posts. **(assumed)**
- [x] Weekly Summary Report is shown as "Coming later" and cannot be turned on. **(Q5)**

### R26: Profile and password
As a student, I want to manage my account, so that my details are correct.
WHEN profile details are saved, THE SYSTEM SHALL validate and store name, email, student ID and school.
Acceptance criteria:
- [x] Name and email are required. An email used by another account is rejected.
- [x] Student ID and school are optional.
- [x] Changing the password needs the current password and signs out other devices.

### R27: Financial preferences
As a student, I want defaults, so that the app suits me.
WHEN preferences are saved, THE SYSTEM SHALL store the default display currency, default monthly target, alert threshold and Auto-Reset setting.
Acceptance criteria:
- [x] The label reads "Default Display Currency".
- [x] New accounts start with NTD, 85% and Auto-Reset on.
- [x] Changing the default target does not change an existing month's budget. **(assumed)**

### R28: Export
As a student, I want copies of my records, so that I can use them elsewhere.
WHEN an export is requested, THE SYSTEM SHALL produce only that student's records.
Acceptance criteria:
- [x] Expense history downloads as a CSV that opens in Excel with Chinese text intact.
- [x] Text that Excel could run as a formula is made safe.
- [x] A monthly report can be saved as a PDF.

### R29: Delete all records
As a student, I want to start over, so that I can clear test data.
WHEN deletion is confirmed, THE SYSTEM SHALL delete that student's expenses, budgets and recurring items.
Acceptance criteria:
- [x] The confirmation says exactly what will be deleted. Cancelling changes nothing.
- [x] The account, profile and preferences are kept. **(assumed)**

## Out of scope
- About, Features, Donate, More and Reports & Alerts
- New Guest Mode features. The existing Guest Mode stays as it is. **(Q4)**
- Live exchange rates, email and push notifications
- Password recovery (on hold)
- Receipt scanning and importing
- Optional if time allows: a static "How It Works" page
