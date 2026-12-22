import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

public class BudgetCoach {

    public record CoachResult(
            String month,
            int daysInMonth,
            int daysElapsed,
            int daysRemaining,
            double safeToSpendDaily,
            double projectedMonthEnd,
            double forecastRatio,
            double projectedOverspend,
            String forecastStatus,
            int noSpendStreakDays
    ) {}

    /** The last day of the month that has already happened: today, or month end for a past month. */
    public static LocalDate referenceDate(YearMonth month, LocalDate today) {
        LocalDate monthEnd = month.atEndOfMonth();
        return today.isAfter(monthEnd) ? monthEnd : today;
    }

    /**
     * @param monthSpent    everything recorded in the month, including later dates
     * @param spentSoFar    the part of monthSpent dated on or before the reference date
     * @param lastSpendDate latest expense on or before the reference date, or null if none
     */
    public CoachResult analyze(YearMonth month,
                               double budget,
                               double monthSpent,
                               double spentSoFar,
                               LocalDate lastSpendDate,
                               LocalDate today) {
        int daysInMonth = month.lengthOfMonth();
        YearMonth currentMonth = YearMonth.from(today);

        int daysElapsed;
        int daysRemaining;
        if (month.equals(currentMonth)) {
            daysElapsed = today.getDayOfMonth();
            daysRemaining = daysInMonth - daysElapsed + 1; // today can still be spent on
        } else if (month.isBefore(currentMonth)) {
            daysElapsed = daysInMonth;
            daysRemaining = 0;
        } else {
            daysElapsed = 0;
            daysRemaining = daysInMonth;
        }

        double remainingBudget = budget - monthSpent;
        double safeToSpendDaily = (remainingBudget > 0 && daysRemaining > 0)
                ? remainingBudget / daysRemaining
                : 0.0;

        // Only past spending sets the daily pace. Later-dated expenses are added once.
        double pace = (daysElapsed > 0) ? spentSoFar / daysElapsed : 0.0;
        double plannedLater = monthSpent - spentSoFar;
        double projectedMonthEnd = Money.round(pace * daysInMonth + plannedLater);

        double forecastRatio = (budget > 0) ? projectedMonthEnd / budget : 0.0;
        double projectedOverspend = (budget > 0) ? Math.max(0.0, projectedMonthEnd - budget) : 0.0;

        String forecastStatus;
        if (budget <= 0) {
            forecastStatus = "NO_BUDGET";
        } else if (forecastRatio < 0.90) {
            forecastStatus = "GREEN";
        } else if (forecastRatio <= 1.00) {
            forecastStatus = "YELLOW";
        } else {
            forecastStatus = "RED";
        }

        int streak = 0;
        if (daysElapsed > 0 && lastSpendDate != null) {
            streak = (int) ChronoUnit.DAYS.between(lastSpendDate, referenceDate(month, today));
        }

        return new CoachResult(
                month.toString(),
                daysInMonth,
                daysElapsed,
                daysRemaining,
                Money.round(safeToSpendDaily),
                projectedMonthEnd,
                Math.round(forecastRatio * 10000.0) / 10000.0,
                Money.round(projectedOverspend),
                forecastStatus,
                streak
        );
    }
}
