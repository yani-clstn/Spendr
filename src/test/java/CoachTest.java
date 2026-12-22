import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CoachTest {

    private static final YearMonth DEC = YearMonth.of(2026, 12);

    private final BudgetCoach coach = new BudgetCoach();
    private final SpendingStats stats = new SpendingStats();
    private final InsightWriter insights = new InsightWriter();

    private LocalDate day(int day) {
        return LocalDate.of(2026, 12, day);
    }

    @Test
    void forecastAddsLaterExpensesOnce() {
        YearMonth nov = YearMonth.of(2026, 11);
        var result = coach.analyze(nov, 8000, 4000, 1000, 0, 0, LocalDate.of(2026, 11, 10));
        assertEquals(6000, result.projectedMonthEnd());
        assertEquals(25, result.pacingPercent());
        assertEquals("GREEN", result.forecastStatus());
        assertEquals(190.48, result.safeToSpendDaily());
    }

    @Test
    void billsCountOnceInTheForecast() {
        // Rent of 2500 on the 1st, plus 100 of everyday spending
        assertEquals(5600, coach.analyze(DEC, 8000, 2600, 2600, 2500, 0, day(1)).projectedMonthEnd());
        // A 450 bill still to come and an expense of 300 dated later
        var result = coach.analyze(DEC, 8000, 3800, 3500, 2500, 450, day(10));
        assertEquals(1000 / 10.0 * 31 + 2500 + 300 + 450, result.projectedMonthEnd());
        assertEquals(350, result.averageDaily(), "the average still includes everything");
    }

    @Test
    void forecastStatusLimits() {
        assertEquals("YELLOW", coach.analyze(DEC, 1000, 900, 900, 0, 0, day(31)).forecastStatus());
        assertEquals("YELLOW", coach.analyze(DEC, 1000, 1000, 1000, 0, 0, day(31)).forecastStatus());
        assertEquals("RED", coach.analyze(DEC, 1000, 1000.01, 1000.01, 0, 0, day(31)).forecastStatus());
        assertEquals("NO_BUDGET", coach.analyze(DEC, 0, 50, 50, 0, 0, day(31)).forecastStatus());
    }

    @Test
    void pastAndFutureMonths() {
        var past = coach.analyze(YearMonth.of(2026, 11), 5000, 100, 100, 0, 0, day(22));
        assertEquals(0, past.daysRemaining());
        assertEquals(0, past.safeToSpendDaily());
        assertEquals(100, past.projectedMonthEnd());
        var future = coach.analyze(YearMonth.of(2027, 1), 3100, 0, 0, 0, 0, day(22));
        assertEquals(100, future.safeToSpendDaily());
        assertEquals(0, future.projectedMonthEnd());
    }

    @Test
    void streaks() {
        assertEquals(new SpendingStats.Streak(0, 0, 0, 1), stats.streak(Map.of(), day(22)));
        Map<LocalDate, Double> days = Map.of(LocalDate.of(2026, 11, 28), 5.0, day(4), 5.0, day(19), 5.0, day(20), 5.0);
        assertEquals(new SpendingStats.Streak(2, 14, 12, 13), stats.streak(days, day(22)));
        assertEquals(new SpendingStats.Streak(24, 24, 0, 1),
                stats.streak(Map.of(LocalDate.of(2026, 11, 28), 5.0), day(22)));
    }

    @Test
    void velocityNeedsTwoWeeks() {
        Map<LocalDate, Double> days = new HashMap<>(Map.of(day(10), 100.0, day(20), 40.0));
        assertEquals("NOT_ENOUGH_DATA", stats.velocity(days, day(22)).trend());
        days.put(day(9), 1.0);
        assertEquals(new SpendingStats.Velocity(40, 101, "SLOWER"), stats.velocity(days, day(22)));
        days.put(day(22), 500.0);
        assertEquals("FASTER", stats.velocity(days, day(22)).trend());
    }

    @Test
    void weekdayPeakCountsEmptyDays() {
        assertNull(stats.weekdayPeak(Map.of(day(20), 40.0), day(22)));
        // Two Tuesdays (15, 22) with one expense, two Wednesdays (9, 16) with one smaller expense
        var peak = stats.weekdayPeak(Map.of(day(9), 100.0, day(15), 410.0), day(22));
        assertEquals("Tuesday", peak.weekday());
        assertEquals(205, peak.average());
    }

    @Test
    void weekRunsSundayToSaturday() {
        var week = stats.week(Map.of(day(20), 5.0, day(26), 7.0, day(27), 9.0), day(22));
        assertEquals("2026-12-20", week.get(0).date());
        assertEquals("Sun", week.get(0).weekday());
        assertEquals(7, week.get(6).amount());
    }

    private BudgetStore.BudgetView view(double spent, List<BudgetStore.CategoryStatus> categories) {
        return new BudgetStore.BudgetView("2026-12", 1000, spent, 1000 - spent, spent / 10, spent > 1000, 5, 0, 0,
                categories, null);
    }

    @Test
    void tipsAndAlerts() {
        var categories = List.of(
                new BudgetStore.CategoryStatus("Food", 0, 100.0, 0.0, "OK"),
                new BudgetStore.CategoryStatus("School", 50, null, null, "OK"),
                new BudgetStore.CategoryStatus("Shopping", 50, 100.0, 50.0, "OK"),
                new BudgetStore.CategoryStatus("Others", 85, 100.0, 85.0, "WARN"),
                new BudgetStore.CategoryStatus("Entertainment", 120, 100.0, 120.0, "HIGH"));
        assertEquals(List.of("NO_SPENDING", "NO_BUDGET", "ON_TRACK", "NEAR", "OVER"),
                insights.tips(view(305, categories)).stream().map(InsightWriter.Tip::status).toList());
        assertEquals(2, insights.budgetAlerts(view(305, categories), 85).size());
        assertEquals("Budget at 85%", insights.budgetAlerts(view(850, List.of()), 85).get(0).title());
        assertTrue(insights.budgetAlerts(view(1200, List.of()), 85).get(0).title().startsWith("Over"));
        assertNull(insights.streakAlert(2));
        assertTrue(insights.streakAlert(4).title().startsWith("3-day"));
        assertTrue(insights.streakAlert(9).title().startsWith("5-day"));
    }
}
