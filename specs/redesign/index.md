# Spendr redesign

Due: first week of January 2027.

| Stage | Status |
|---|---|
| [Requirements](requirements.md) | Approved on 2026-12-22 |
| [Design](design.md) | Approved on 2026-12-22 |
| [Tasks](tasks.md) | Approved on 2026-12-22 |

## Decisions

These gaps were settled when the requirements were approved.

- **Q1. Later-dated expenses in the forecast.** The answers say to keep the current fix, but the written formula leaves these expenses out completely. The current fix keeps them out of the daily pace, then adds them once. Decision: keep adding them, so the forecast is never lower than what is already recorded.
- **Q2. Copied category budgets above the new limit.** The previous month's category budgets can total more than the default target. Decision: do not copy them, and tell the student why.
- **Q3. Bills with Auto-Log off.** The document gives no way to mark them as logged. Decision: add a "Log now" button.
- **Q4. Guest Mode.** It is out of scope for the redesign but already works. Decision: keep it unchanged.
- **Q5. Weekly Summary Report.** It needs an email service. Decision: show it as "Coming later".

- **Q6. Bills in the forecast.** Treating rent as daily spending gave a very high forecast early in the month. Decision: count each recurring bill once, outside the daily pace.

## Built

All 25 tasks are done, including the optional ones. The exchange rates are approximate and dated 2026-12-18: USD from the Central Bank of the R.O.C., and EUR and PHP worked out from it with European Central Bank rates.

## Next steps
1. The team tries every page and reviews the code.
2. Merge `feature/redesign`.
3. Update the forecast formula in the proposal document.
