import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.Set;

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

    public CoachResult analyze(String monthStr,
                               double budget,
                               double monthSpent,
                               Map<LocalDate, Double> dailyTotals,
                               LocalDate today) {
        YearMonth ym = YearMonth.parse(monthStr);
        int daysInMonth = ym.lengthOfMonth();

        LocalDate referenceDate;
        int daysElapsed;
        if (YearMonth.from(today).equals(ym)) {
            referenceDate = today;
            daysElapsed = today.getDayOfMonth();
        } else if (today.isAfter(ym.atEndOfMonth())) {
            referenceDate = ym.atEndOfMonth();
            daysElapsed = daysInMonth;
        } else {
            // Future month relative to today
            referenceDate = ym.atDay(1);
            daysElapsed = 0;
        }

        int daysRemaining = YearMonth.from(today).equals(ym)
                ? Math.max(1, daysInMonth - today.getDayOfMonth() + 1)
                : (today.isAfter(ym.atEndOfMonth()) ? 1 : daysInMonth);

        double remainingBudget = budget - monthSpent;
        double safeToSpendDaily = (budget > 0 && remainingBudget > 0)
                ? remainingBudget / daysRemaining
                : 0.0;

        double projectedMonthEnd = (daysElapsed > 0)
                ? (monthSpent / daysElapsed) * daysInMonth
                : 0.0;

        double forecastRatio = (budget > 0) ? (projectedMonthEnd / budget) : 0.0;
        double projectedOverspend = (budget > 0 && projectedMonthEnd > budget)
                ? (projectedMonthEnd - budget)
                : 0.0;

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

        int streak = calculateNoSpendStreak(ym, referenceDate, dailyTotals);

        return new CoachResult(
                monthStr,
                daysInMonth,
                daysElapsed,
                daysRemaining,
                round2(safeToSpendDaily),
                round2(projectedMonthEnd),
                round4(forecastRatio),
                round2(projectedOverspend),
                forecastStatus,
                streak
        );
    }

    private int calculateNoSpendStreak(YearMonth ym, LocalDate referenceDate, Map<LocalDate, Double> dailyTotals) {
        if (dailyTotals == null || dailyTotals.isEmpty()) {
            return 0;
        }
        if (YearMonth.from(referenceDate).isBefore(ym)) {
            return 0;
        }

        Set<LocalDate> spentDays = dailyTotals.keySet();
        LocalDate earliestTracked = spentDays.stream().min(LocalDate::compareTo).orElse(referenceDate);

        int streak = 0;
        LocalDate cursor = referenceDate;
        while (!cursor.isBefore(earliestTracked)) {
            double spentOnDay = dailyTotals.getOrDefault(cursor, 0.0);
            if (spentOnDay > 0.0) {
                break;
            }
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private double round4(double val) {
        return Math.round(val * 10000.0) / 10000.0;
    }
}