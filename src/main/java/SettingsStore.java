import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Each student's preferences. A student without a saved row uses the defaults. */
public class SettingsStore {

    public static final List<String> CURRENCIES = List.of("NTD", "PHP", "USD", "EUR");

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
        if (!CURRENCIES.contains(p.displayCurrency())) return "Unknown currency.";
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
