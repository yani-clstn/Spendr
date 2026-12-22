import java.time.LocalDate;
import java.time.YearMonth;

/** Safe-to-spend and the month-end forecast. */
public class BudgetCoach {

    /** pacingPercent is positive when under the budget and negative when over it. */
    public record CoachResult(
            int daysInMonth,
            int daysElapsed,
            int daysRemaining,
            double averageDaily,
            double safeToSpendDaily,
            double projectedMonthEnd,
            double forecastPercent,
            double pacingPercent,
            String forecastStatus
    ) {}

    /** The last day of the month that has already happened: today, or month end for a past month. */
    public static LocalDate referenceDate(YearMonth month, LocalDate today) {
        LocalDate monthEnd = month.atEndOfMonth();
        return today.isAfter(monthEnd) ? monthEnd : today;
    }

    /** Counts today, because it can still be spent on. A past month has 0 days left. */
    public static int daysRemaining(YearMonth month, LocalDate today) {
        YearMonth currentMonth = YearMonth.from(today);
        if (month.isBefore(currentMonth)) return 0;
        if (month.isAfter(currentMonth)) return month.lengthOfMonth();
        return month.lengthOfMonth() - today.getDayOfMonth() + 1;
    }

    /**
     * @param monthSpent     everything recorded in the month, including later dates
     * @param spentSoFar     the part of monthSpent dated on or before the reference date
     * @param recurringSoFar the part of spentSoFar that came from recurring bills
     * @param upcomingBills  recurring bills still due this month that are not logged yet
     */
    public CoachResult analyze(YearMonth month, double budget, double monthSpent, double spentSoFar,
                               double recurringSoFar, double upcomingBills, LocalDate today) {
        int daysInMonth = month.lengthOfMonth();
        int daysRemaining = daysRemaining(month, today);
        int daysElapsed;
        if (month.equals(YearMonth.from(today))) {
            daysElapsed = today.getDayOfMonth();
        } else {
            daysElapsed = daysInMonth - daysRemaining;
        }

        double remainingBudget = budget - monthSpent;
        double safeToSpendDaily = (remainingBudget > 0 && daysRemaining > 0) ? remainingBudget / daysRemaining : 0;

        double averageDaily = (daysElapsed > 0) ? spentSoFar / daysElapsed : 0;

        // Only everyday spending sets the pace. Rent paid on the 1st does not mean rent every day,
        // so bills and later-dated expenses are added once.
        double everydayPace = (daysElapsed > 0) ? (spentSoFar - recurringSoFar) / daysElapsed : 0;
        double plannedLater = monthSpent - spentSoFar;
        double projectedMonthEnd = Money.round(
                everydayPace * daysInMonth + recurringSoFar + plannedLater + upcomingBills);

        String forecastStatus;
        if (budget <= 0) {
            forecastStatus = "NO_BUDGET";
        } else if (projectedMonthEnd < budget * 0.90) {
            forecastStatus = "GREEN";
        } else if (projectedMonthEnd <= budget) {
            forecastStatus = "YELLOW";
        } else {
            forecastStatus = "RED";
        }

        return new CoachResult(
                daysInMonth,
                daysElapsed,
                daysRemaining,
                Money.round(averageDaily),
                Money.round(safeToSpendDaily),
                projectedMonthEnd,
                Money.percent(projectedMonthEnd, budget),
                Money.percent(budget - projectedMonthEnd, budget),
                forecastStatus
        );
    }
}
