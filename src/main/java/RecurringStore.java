import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Regular bills, and the record of which due dates have been logged as expenses. */
public class RecurringStore {

    public record ItemRequest(String name, String category, double amount, String frequency, int dueDay,
                              Integer dueMonth, boolean autoLog) {
        DueDates.Schedule schedule() {
            return new DueDates.Schedule(frequency, dueDay, dueMonth);
        }
    }

    /** status is LOGGED when nothing is left to log this month, otherwise UPCOMING. */
    public record Item(int id, String name, String category, double amount, String frequency, int dueDay,
                       Integer dueMonth, boolean autoLog, String status, String nextDue, boolean canLogNow) {}

    public record Summary(double monthlyTotal, int activeItems, double logged, int loggedCount,
                          double upcoming, int upcomingCount) {}

    public record Overview(List<Item> items, Summary summary) {}

    private record Row(int id, int userId, String name, String category, double amount, DueDates.Schedule schedule,
                       boolean autoLog, LocalDate autoLogFrom, LocalDate createdOn) {}

    /** Returns an error message, or null if the item is valid. */
    public String validate(ItemRequest r) {
        String error = FinanceStore.validateText("Name", r.name());
        if (error == null) error = FinanceStore.validateCategory(r.category());
        if (error == null) error = Money.validate("Amount", r.amount());
        if (error == null) error = DueDates.validate(r.schedule());
        return error;
    }

    public void add(int userId, ItemRequest r, LocalDate today) throws SQLException {
        Database.update("INSERT INTO recurring_items (user_id, name, category, amount, frequency, due_day, due_month, "
                        + "auto_log, auto_log_from, created_on) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, r.name().trim(), r.category(), Money.round(r.amount()), r.frequency(), r.dueDay(),
                dueMonth(r), r.autoLog() ? 1 : 0, r.autoLog() ? today.toString() : null, today.toString());
    }

    /** Expenses that were already logged stay unchanged. Returns false if this user has no such item. */
    public boolean update(int userId, int id, ItemRequest r, LocalDate today) throws SQLException {
        return Database.transaction(con -> {
            Row old = findRow(con, userId, id);
            if (old == null) return false;
            // Turning Auto-Log on starts from today, so earlier bills are not logged by surprise
            LocalDate from = !r.autoLog() ? null : old.autoLog() ? old.autoLogFrom() : today;
            Database.update(con, "UPDATE recurring_items SET name = ?, category = ?, amount = ?, frequency = ?, "
                            + "due_day = ?, due_month = ?, auto_log = ?, auto_log_from = ? WHERE id = ?",
                    r.name().trim(), r.category(), Money.round(r.amount()), r.frequency(), r.dueDay(), dueMonth(r),
                    r.autoLog() ? 1 : 0, from == null ? null : from.toString(), id);
            return true;
        });
    }

    private Integer dueMonth(ItemRequest r) {
        return r.frequency().equals("YEARLY") ? r.dueMonth() : null;
    }

    /**
     * Expenses that were already logged are kept, and keep their recurring_id so the forecast still
     * treats them as bills. Ids are never reused. Returns false if this user has no such item.
     */
    public boolean delete(int userId, int id) throws SQLException {
        return Database.transaction(con -> {
            if (findRow(con, userId, id) == null) return false;
            Database.update(con, "DELETE FROM recurring_logs WHERE recurring_id = ?", id);
            Database.update(con, "DELETE FROM recurring_items WHERE id = ?", id);
            return true;
        });
    }

    /** Logs every unlogged due date up to today for all Auto-Log items. Returns the number logged. */
    public int logDue(LocalDate today) throws SQLException {
        return Database.transaction(con -> {
            int logged = 0;
            List<Row> rows = Database.query(con, "SELECT * FROM recurring_items WHERE auto_log = 1", this::readRow);
            for (Row row : rows) {
                for (LocalDate due : DueDates.between(row.schedule(), row.autoLogFrom(), today)) {
                    if (log(con, row, due)) logged++;
                }
            }
            return logged;
        });
    }

    /** Logs the earliest unlogged bill of this month. Returns an error message, or null when logged. */
    public String logNow(int userId, int id, LocalDate today) throws SQLException {
        return Database.transaction(con -> {
            Row row = findRow(con, userId, id);
            if (row == null) return "Recurring item not found.";
            List<LocalDate> open = unlogged(con, row, YearMonth.from(today));
            if (open.isEmpty()) return "Nothing left to log this month.";
            log(con, row, open.get(0));
            return null;
        });
    }

    /** The log row stays even if the expense is deleted later, so a due date is never logged twice. */
    private boolean log(Connection con, Row row, LocalDate due) throws SQLException {
        int added = Database.update(con, "INSERT OR IGNORE INTO recurring_logs (recurring_id, due_date) VALUES (?, ?)",
                row.id(), due.toString());
        if (added == 0) return false;
        int expenseId = Database.insert(con, "INSERT INTO expenses "
                        + "(expense_date, category, description, amount, user_id, recurring_id) VALUES (?, ?, ?, ?, ?, ?)",
                due.toString(), row.category(), row.name(), row.amount(), row.userId(), row.id());
        Database.update(con, "UPDATE recurring_logs SET expense_id = ? WHERE recurring_id = ? AND due_date = ?",
                expenseId, row.id(), due.toString());
        return true;
    }

    public Overview overview(int userId, LocalDate today) throws SQLException {
        YearMonth month = YearMonth.from(today);
        List<Item> items = new ArrayList<>();
        double monthlyTotal = 0;
        double logged = 0;
        double upcoming = 0;
        int loggedCount = 0;
        int upcomingCount = 0;

        try (Connection con = Database.getConnection()) {
            List<Row> rows = Database.query(con, "SELECT * FROM recurring_items WHERE user_id = ? ORDER BY name, id",
                    this::readRow, userId);
            for (Row row : rows) {
                int dueThisMonth = DueDates.between(row.schedule(), month.atDay(1), month.atEndOfMonth()).size();
                List<LocalDate> open = unlogged(con, row, month);
                int done = loggedDates(con, row, month).size();
                monthlyTotal += dueThisMonth * row.amount();
                upcoming += open.size() * row.amount();
                upcomingCount += open.size();

                LocalDate next = open.isEmpty()
                        ? DueDates.nextFrom(row.schedule(), month.plusMonths(1).atDay(1)) : open.get(0);
                items.add(new Item(row.id(), row.name(), row.category(), row.amount(), row.schedule().frequency(),
                        row.schedule().dueDay(), row.schedule().dueMonth(), row.autoLog(),
                        open.isEmpty() && done > 0 ? "LOGGED" : "UPCOMING", next.toString(), !open.isEmpty()));
            }
            // Uses the real expenses, so deleted ones and later price changes are not miscounted
            List<Double> paid = Database.query(con, "SELECT amount FROM expenses "
                            + "WHERE user_id = ? AND recurring_id IS NOT NULL AND substr(expense_date, 1, 7) = ?",
                    rs -> rs.getDouble(1), userId, month.toString());
            loggedCount = paid.size();
            for (double amount : paid) logged += amount;
        }
        return new Overview(items, new Summary(Money.round(monthlyTotal), items.size(), Money.round(logged),
                loggedCount, Money.round(upcoming), upcomingCount));
    }

    /** Auto-Log items that will be logged on the given date. */
    public List<Item> autoLogOn(int userId, LocalDate date, LocalDate today) throws SQLException {
        return overview(userId, today).items().stream()
                .filter(item -> item.autoLog() && DueDates.isDue(
                        new DueDates.Schedule(item.frequency(), item.dueDay(), item.dueMonth()), date))
                // A later next date means this one was already logged by hand
                .filter(item -> item.nextDue().compareTo(date.toString()) <= 0)
                .toList();
    }

    private Set<LocalDate> loggedDates(Connection con, Row row, YearMonth month) throws SQLException {
        return new TreeSet<>(Database.query(con,
                "SELECT due_date FROM recurring_logs WHERE recurring_id = ? AND substr(due_date, 1, 7) = ?",
                rs -> LocalDate.parse(rs.getString(1)), row.id(), month.toString()));
    }

    /** Due dates this month that are not logged. Dates before the item was created do not count. */
    private List<LocalDate> unlogged(Connection con, Row row, YearMonth month) throws SQLException {
        Set<LocalDate> logged = loggedDates(con, row, month);
        LocalDate first = row.createdOn().isAfter(month.atDay(1)) ? row.createdOn() : month.atDay(1);
        return DueDates.between(row.schedule(), first, month.atEndOfMonth()).stream()
                .filter(date -> !logged.contains(date)).toList();
    }

    private Row findRow(Connection con, int userId, int id) throws SQLException {
        List<Row> rows = Database.query(con, "SELECT * FROM recurring_items WHERE id = ? AND user_id = ?",
                this::readRow, id, userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Row readRow(ResultSet rs) throws SQLException {
        int dueMonth = rs.getInt("due_month"); // 0 when empty
        String from = rs.getString("auto_log_from");
        return new Row(rs.getInt("id"), rs.getInt("user_id"), rs.getString("name"), rs.getString("category"),
                rs.getDouble("amount"),
                new DueDates.Schedule(rs.getString("frequency"), rs.getInt("due_day"), dueMonth == 0 ? null : dueMonth),
                rs.getInt("auto_log") == 1, from == null ? null : LocalDate.parse(from),
                LocalDate.parse(rs.getString("created_on")));
    }
}
