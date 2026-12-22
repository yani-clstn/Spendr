import java.sql.SQLException;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Each student's profile and preferences. A student without a saved row uses the defaults. */
public class SettingsStore {

    public static final List<String> CURRENCIES = List.of("NTD", "PHP", "USD", "EUR");

    public record Profile(String name, String email, String studentId, String school) {}

    /** defaultBudget is null when the student has not chosen one. */
    public record Preferences(String displayCurrency, Double defaultBudget, int alertThreshold, boolean autoReset) {}

    /** updatedOn is the oldest date among the rates. */
    public record Rates(String displayCurrency, Map<String, Double> perNtd, String updatedOn) {}

    public record Alerts(boolean daily, boolean overspend, boolean streak, boolean autoLog) {}

    public Preferences getPreferences(int userId) throws SQLException {
        List<Preferences> rows = Database.query("SELECT * FROM settings WHERE user_id = ?", rs -> {
            double budget = rs.getDouble("default_budget"); // 0 when empty
            return new Preferences(rs.getString("display_currency"), budget > 0 ? budget : null,
                    rs.getInt("alert_threshold"), rs.getInt("auto_reset") == 1);
        }, userId);
        return rows.isEmpty() ? new Preferences("NTD", null, 85, true) : rows.get(0);
    }

    /** Returns an error message, or null when saved. */
    public String savePreferences(int userId, Preferences p) throws SQLException {
        if (p.displayCurrency() == null || !CURRENCIES.contains(p.displayCurrency())) return "Unknown currency.";
        if (p.alertThreshold() < 50 || p.alertThreshold() > 100) return "The alert threshold must be 50% to 100%.";
        if (p.defaultBudget() != null) {
            String error = Money.validate("Default budget", p.defaultBudget());
            if (error != null) return error;
        }
        save(userId, "display_currency = ?, default_budget = ?, alert_threshold = ?, auto_reset = ?",
                p.displayCurrency(), p.defaultBudget() == null ? null : Money.round(p.defaultBudget()),
                p.alertThreshold(), p.autoReset() ? 1 : 0);
        return null;
    }

    /** Rates multiply an NTD amount. They are used for display only. */
    public Rates getRates(int userId) throws SQLException {
        Map<String, Double> perNtd = new LinkedHashMap<>();
        List<String> dates = Database.query("SELECT * FROM currency_rates", rs -> {
            perNtd.put(rs.getString("code"), rs.getDouble("per_ntd"));
            return rs.getString("updated_on");
        });
        return new Rates(getPreferences(userId).displayCurrency(), perNtd, Collections.min(dates));
    }

    public Alerts getAlerts(int userId) throws SQLException {
        List<Alerts> rows = Database.query("SELECT * FROM settings WHERE user_id = ?",
                rs -> new Alerts(rs.getInt("alert_daily") == 1, rs.getInt("alert_overspend") == 1,
                        rs.getInt("alert_streak") == 1, rs.getInt("alert_autolog") == 1), userId);
        return rows.isEmpty() ? new Alerts(true, true, true, true) : rows.get(0);
    }

    public void saveAlerts(int userId, Alerts a) throws SQLException {
        save(userId, "alert_daily = ?, alert_overspend = ?, alert_streak = ?, alert_autolog = ?",
                a.daily() ? 1 : 0, a.overspend() ? 1 : 0, a.streak() ? 1 : 0, a.autoLog() ? 1 : 0);
    }

    public Profile getProfile(int userId) throws SQLException {
        return Database.query("SELECT u.name, u.email, COALESCE(s.student_id, '') AS student_id, "
                        + "COALESCE(s.school, '') AS school FROM users u LEFT JOIN settings s ON s.user_id = u.id "
                        + "WHERE u.id = ?",
                rs -> new Profile(rs.getString("name"), rs.getString("email"), rs.getString("student_id"),
                        rs.getString("school")), userId).get(0);
    }

    /** Returns an error message, or null when saved. */
    public String saveProfile(int userId, Profile p) throws SQLException {
        String error = AuthStore.validateNameAndEmail(p.name(), p.email());
        if (error != null) return error;
        String studentId = p.studentId() == null ? "" : p.studentId().trim();
        String school = p.school() == null ? "" : p.school().trim();
        if (studentId.length() > 100 || school.length() > 100) return "Student ID and school can have 100 characters.";
        String email = AuthStore.cleanEmail(p.email());
        return Database.transaction(con -> {
            if (!Database.query(con, "SELECT 1 FROM users WHERE email = ? AND id <> ?", rs -> 1, email, userId).isEmpty()) {
                return "Another account already uses this email.";
            }
            Database.update(con, "UPDATE users SET name = ?, email = ? WHERE id = ?", p.name().trim(), email, userId);
            Database.update(con, "INSERT INTO settings (user_id, student_id, school) VALUES (?, ?, ?) "
                            + "ON CONFLICT(user_id) DO UPDATE SET student_id = excluded.student_id, school = excluded.school",
                    userId, studentId, school);
            return null;
        });
    }

    /** Deletes expenses, budgets and recurring items. The account, profile and preferences stay. */
    public void deleteRecords(int userId, YearMonth currentMonth) throws SQLException {
        Database.transaction(con -> {
            Database.update(con, "DELETE FROM recurring_logs WHERE recurring_id IN "
                    + "(SELECT id FROM recurring_items WHERE user_id = ?)", userId);
            for (String table : List.of("expenses", "recurring_items", "budgets", "category_budgets", "month_setup")) {
                Database.update(con, "DELETE FROM " + table + " WHERE user_id = ?", userId);
            }
            // Marks this month as prepared, so Auto-Reset does not create a budget again straight away
            return Database.update(con, "INSERT INTO month_setup (user_id, month) VALUES (?, ?)",
                    userId, currentMonth.toString());
        });
    }

    /** columns is always fixed text from this class, never user input. */
    private void save(int userId, String columns, Object... values) throws SQLException {
        Database.transaction(con -> {
            Database.update(con, "INSERT OR IGNORE INTO settings (user_id) VALUES (?)", userId);
            Object[] all = Arrays.copyOf(values, values.length + 1);
            all[values.length] = userId;
            return Database.update(con, "UPDATE settings SET " + columns + " WHERE user_id = ?", all);
        });
    }
}
