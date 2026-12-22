import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Patterns in daily spending. Every method receives the total per day, up to the date it looks at. */
public class SpendingStats {

    /** toTie and toBeat are the extra no-spend days needed. toTie is 0 when the current streak is the best. */
    public record Streak(int current, int best, int toTie, int toBeat) {}

    /** trend is FASTER, SLOWER, SAME or NOT_ENOUGH_DATA. */
    public record Velocity(double last7Days, double previous7Days, String trend) {}

    public record WeekdayPeak(String weekday, double average) {}

    public record DayTotal(String date, String weekday, double amount) {}

    private static final int VELOCITY_DAYS = 14;
    private static final int PEAK_DAYS = 8 * 7;

    /** Counts days without an expense, starting from the first expense ever logged. */
    public Streak streak(Map<LocalDate, Double> dailyTotals, LocalDate today) {
        if (dailyTotals.isEmpty()) return new Streak(0, 0, 0, 1);
        TreeSet<LocalDate> dates = new TreeSet<>(dailyTotals.keySet());
        int current = (int) ChronoUnit.DAYS.between(dates.last(), today);
        int best = current;
        LocalDate previous = null;
        for (LocalDate date : dates) {
            if (previous != null) {
                best = Math.max(best, (int) ChronoUnit.DAYS.between(previous, date) - 1);
            }
            previous = date;
        }
        return new Streak(current, best, best - current, best - current + 1);
    }

    /** Compares the last 7 days with the 7 days before. */
    public Velocity velocity(Map<LocalDate, Double> dailyTotals, LocalDate today) {
        double last = total(dailyTotals, today.minusDays(6), today);
        double previous = total(dailyTotals, today.minusDays(13), today.minusDays(7));
        String trend;
        if (daysOfHistory(dailyTotals, today) < VELOCITY_DAYS) {
            trend = "NOT_ENOUGH_DATA";
        } else if (last > previous) {
            trend = "FASTER";
        } else {
            trend = last < previous ? "SLOWER" : "SAME";
        }
        return new Velocity(last, previous, trend);
    }

    /** The weekday with the highest average over the last 8 weeks, or null without 2 weeks of data. */
    public WeekdayPeak weekdayPeak(Map<LocalDate, Double> dailyTotals, LocalDate today) {
        int days = (int) Math.min(PEAK_DAYS, daysOfHistory(dailyTotals, today));
        if (days < VELOCITY_DAYS) return null;

        double[] totals = new double[8];
        int[] counts = new int[8];
        for (int i = 0; i < days; i++) {
            LocalDate date = today.minusDays(i);
            int weekday = date.getDayOfWeek().getValue(); // 1 (Monday) to 7 (Sunday)
            totals[weekday] += dailyTotals.getOrDefault(date, 0.0);
            counts[weekday]++; // a day without spending counts as 0
        }
        WeekdayPeak peak = null;
        for (int weekday = 1; weekday <= 7; weekday++) {
            double average = Money.round(totals[weekday] / counts[weekday]);
            if (average > 0 && (peak == null || average > peak.average())) {
                peak = new WeekdayPeak(DayOfWeek.of(weekday).getDisplayName(TextStyle.FULL, Locale.ENGLISH), average);
            }
        }
        return peak;
    }

    /** Sunday to Saturday of the week that contains the date. */
    public List<DayTotal> week(Map<LocalDate, Double> dailyTotals, LocalDate date) {
        List<DayTotal> days = new ArrayList<>();
        LocalDate sunday = FinanceStore.weekOf(date).from();
        for (int i = 0; i < 7; i++) {
            LocalDate day = sunday.plusDays(i);
            days.add(new DayTotal(day.toString(), day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    dailyTotals.getOrDefault(day, 0.0)));
        }
        return days;
    }

    private long daysOfHistory(Map<LocalDate, Double> dailyTotals, LocalDate today) {
        return dailyTotals.keySet().stream().min(LocalDate::compareTo)
                .map(first -> ChronoUnit.DAYS.between(first, today) + 1).orElse(0L);
    }

    private double total(Map<LocalDate, Double> dailyTotals, LocalDate from, LocalDate to) {
        double total = 0;
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            total += dailyTotals.getOrDefault(day, 0.0);
        }
        return Money.round(total);
    }
}
