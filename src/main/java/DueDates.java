import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Works out when recurring items fall due. */
public class DueDates {

    public static final List<String> FREQUENCIES = List.of("MONTHLY", "WEEKLY", "YEARLY");

    /**
     * @param dueDay   1 to 31, or 1 (Monday) to 7 (Sunday) for weekly items
     * @param dueMonth 1 to 12 for yearly items, otherwise null
     */
    public record Schedule(String frequency, int dueDay, Integer dueMonth) {}

    /** Returns an error message, or null if the schedule is valid. */
    public static String validate(Schedule s) {
        if (s.frequency() == null || !FREQUENCIES.contains(s.frequency())) return "Unknown frequency.";
        int lastDay = 31;
        if (s.frequency().equals("WEEKLY")) lastDay = 7;
        if (s.frequency().equals("YEARLY")) {
            if (s.dueMonth() == null || s.dueMonth() < 1 || s.dueMonth() > 12) return "Choose a due date.";
            lastDay = YearMonth.of(2024, s.dueMonth()).lengthOfMonth(); // a leap year, so Feb 29 is allowed
        }
        return s.dueDay() < 1 || s.dueDay() > lastDay ? "Choose a valid due date." : null;
    }

    /** A day that a month does not have, such as the 31st, falls on that month's last day. */
    public static boolean isDue(Schedule s, LocalDate date) {
        if (s.frequency().equals("WEEKLY")) return date.getDayOfWeek().getValue() == s.dueDay();
        if (s.frequency().equals("YEARLY") && date.getMonthValue() != s.dueMonth()) return false;
        return date.getDayOfMonth() == Math.min(s.dueDay(), date.lengthOfMonth());
    }

    /** Every due date from first to last, including both. */
    public static List<LocalDate> between(Schedule s, LocalDate first, LocalDate last) {
        if (first.isAfter(last)) return List.of();
        return first.datesUntil(last.plusDays(1)).filter(date -> isDue(s, date)).toList();
    }

    public static LocalDate nextFrom(Schedule s, LocalDate date) {
        while (!isDue(s, date)) date = date.plusDays(1);
        return date;
    }
}
