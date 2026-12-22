# Spendr redesign

| Stage | Status |
|---|---|
| [Requirements](requirements.md) | Approved on 2026-12-22 |
| Design | Not started |
| Tasks | Not started |

## Decisions

These gaps were settled when the requirements were approved.

- **Q1. Later-dated expenses in the forecast.** The answers say to keep the current fix, but the written formula leaves these expenses out completely. The current fix keeps them out of the daily pace, then adds them once. Decision: keep adding them, so the forecast is never lower than what is already recorded.
- **Q2. Copied category budgets above the new limit.** The previous month's category budgets can total more than the default target. Decision: do not copy them, and tell the student why.
- **Q3. Bills with Auto-Log off.** The document gives no way to mark them as logged. Decision: add a "Log now" button.
- **Q4. Guest Mode.** It is out of scope for the redesign but already works. Decision: keep it unchanged.
- **Q5. Weekly Summary Report.** It needs an email service. Decision: show it as "Coming later".

## Next steps
1. Write the design: database, API and pages.
2. Write the ordered task list.
3. Start building with the first task.
