import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Expenses and their totals. */
public class FinanceStore {

    public static final List<String> CATEGORIES = List.of(
            "Food", "Transportation", "School", "Shopping", "Entertainment", "Others"
    );

    private static final int MAX_DESCRIPTION = 200;

    /** expenseTime and recurring are set by the server and ignored in requests. */
    public record Expense(Integer id, String expenseDate, String expenseTime, String category,
                          String description, double amount, boolean recurring) {}

    public record ExpenseSummary(double total, int count, String topCategory, double topPercent) {}

    public record DateRange(LocalDate from, LocalDate to) {}

    public String validateExpense(Expense e) {
        if (e == null) return "Invalid request body.";
        if (!isValidDate(e.expenseDate())) return "Invalid date. Use YYYY-MM-DD.";
        String error = validateCategory(e.category());
        if (error == null) error = validateText("Description", e.description());
        if (error == null) error = Money.validate("Amount", e.amount());
        return error;
    }

    public static boolean isValidDate(String date) {
        try {
            return date != null && date.length() == 10 && LocalDate.parse(date) != null;
        } catch (Exception ex) {
            return false;
        }
    }

    public static String validateCategory(String category) {
        if (category == null || category.isBlank()) return "Category is required.";
        return CATEGORIES.contains(category) ? null : "Unknown category.";
    }

    public static String validateText(String label, String text) {
        if (text == null || text.isBlank()) return label + " is required.";
        return text.trim().length() > MAX_DESCRIPTION ? label + " is too long." : null;
    }

    public void addExpense(int userId, Expense e, LocalTime time) throws SQLException {
        Database.update("INSERT INTO expenses (expense_date, expense_time, category, description, amount, user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                e.expenseDate(), time.format(DateTimeFormatter.ofPattern("HH:mm")), e.category(),
                e.description().trim(), Money.round(e.amount()), userId);
    }

    /** Keeps the original time. Returns false if this user has no expense with that id. */
    public boolean updateExpense(int userId, int id, Expense e) throws SQLException {
        return Database.update("UPDATE expenses SET expense_date = ?, category = ?, description = ?, amount = ? "
                        + "WHERE id = ? AND user_id = ?",
                e.expenseDate(), e.category(), e.description().trim(), Money.round(e.amount()), id, userId) > 0;
    }

    /** Returns false if this user has no expense with that id. */
    public boolean deleteExpense(int userId, int id) throws SQLException {
        return Database.update("DELETE FROM expenses WHERE id = ? AND user_id = ?", id, userId) > 0;
    }

    /** Newest first. Empty search text, an empty category, and a null range each match everything. */
    public List<Expense> findExpenses(int userId, String search, String category, DateRange range)
            throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM expenses WHERE user_id = ?");
        List<Object> values = new ArrayList<>(List.of(userId));
        if (search != null && !search.isBlank()) {
            sql.append(" AND instr(lower(description), lower(?)) > 0");
            values.add(search.trim());
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            values.add(category);
        }
        if (range != null) {
            sql.append(" AND expense_date BETWEEN ? AND ?");
            values.add(range.from().toString());
            values.add(range.to().toString());
        }
        sql.append(" ORDER BY expense_date DESC, expense_time DESC, id DESC");
        return Database.query(sql.toString(), this::readExpense, values.toArray());
    }

    private Expense readExpense(ResultSet rs) throws SQLException {
        int recurringId = rs.getInt("recurring_id"); // 0 when empty
        return new Expense(rs.getInt("id"), rs.getString("expense_date"), rs.getString("expense_time"),
                rs.getString("category"), rs.getString("description"), rs.getDouble("amount"), recurringId > 0);
    }

    /** Returns null for "all dates" and for unknown names. Weeks run from Sunday to Saturday. */
    public static DateRange namedRange(String name, LocalDate today) {
        if (name == null) return null;
        YearMonth month = YearMonth.from(today);
        return switch (name) {
            case "week" -> weekOf(today);
            case "month" -> new DateRange(month.atDay(1), month.atEndOfMonth());
            case "lastMonth" -> new DateRange(month.minusMonths(1).atDay(1), month.minusMonths(1).atEndOfMonth());
            default -> null;
        };
    }

    public static DateRange weekOf(LocalDate date) {
        LocalDate sunday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        return new DateRange(sunday, sunday.plusDays(6));
    }

    public ExpenseSummary summarize(List<Expense> expenses) {
        Map<String, Double> totals = new LinkedHashMap<>();
        double total = 0;
        for (Expense e : expenses) {
            totals.merge(e.category(), e.amount(), Double::sum);
            total += e.amount();
        }
        String top = null;
        for (String category : totals.keySet()) {
            if (top == null || totals.get(category) > totals.get(top)) top = category;
        }
        double percent = top == null ? 0 : Money.percent(totals.get(top), total);
        return new ExpenseSummary(Money.round(total), expenses.size(), top, percent);
    }

    /** Total of the month's expenses dated on or before lastDate. */
    public double getMonthSpentThrough(int userId, YearMonth month, LocalDate lastDate) throws SQLException {
        return Money.round(Database.query("SELECT COALESCE(SUM(amount), 0) FROM expenses "
                        + "WHERE user_id = ? AND substr(expense_date, 1, 7) = ? AND expense_date <= ?",
                rs -> rs.getDouble(1), userId, month.toString(), lastDate.toString()).get(0));
    }

    /** The part of getMonthSpentThrough that came from recurring bills. */
    public double getRecurringSpentThrough(int userId, YearMonth month, LocalDate lastDate) throws SQLException {
        return Money.round(Database.query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE user_id = ? "
                        + "AND recurring_id IS NOT NULL AND substr(expense_date, 1, 7) = ? AND expense_date <= ?",
                rs -> rs.getDouble(1), userId, month.toString(), lastDate.toString()).get(0));
    }

    public double getMonthSpent(int userId, YearMonth month) throws SQLException {
        return getMonthSpentThrough(userId, month, month.atEndOfMonth());
    }

    /** Spending per category for the month. Every category is present, even at 0. */
    public Map<String, Double> getCategoryTotals(int userId, YearMonth month) throws SQLException {
        Map<String, Double> totals = new LinkedHashMap<>();
        for (String category : CATEGORIES) totals.put(category, 0.0);
        Database.query("SELECT category, SUM(amount) AS total FROM expenses "
                + "WHERE user_id = ? AND substr(expense_date, 1, 7) = ? GROUP BY category", rs -> {
            // Records from the first version may have other names
            String category = CATEGORIES.contains(rs.getString("category")) ? rs.getString("category") : "Others";
            return totals.merge(category, rs.getDouble("total"), Double::sum);
        }, userId, month.toString());
        totals.replaceAll((category, total) -> Money.round(total));
        return totals;
    }

    /** Total per day on or before lastDate, for every day that has an expense. */
    public Map<LocalDate, Double> getDailyTotals(int userId, LocalDate lastDate) throws SQLException {
        Map<LocalDate, Double> totals = new HashMap<>();
        Database.query("SELECT expense_date, SUM(amount) AS total FROM expenses "
                        + "WHERE user_id = ? AND expense_date <= ? GROUP BY expense_date",
                rs -> totals.put(LocalDate.parse(rs.getString("expense_date")), Money.round(rs.getDouble("total"))),
                userId, lastDate.toString());
        return totals;
    }
}
