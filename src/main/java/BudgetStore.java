import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Monthly limits and category budgets. */
public class BudgetStore {

    /** budget and percent are null when the category has no budget. level is OK, WARN (80%) or HIGH (90%). */
    public record CategoryStatus(String category, double spent, Double budget, Double percent, String level) {}

    /** budget is 0 when no limit is set. */
    public record BudgetView(String month, double budget, double spent, double remaining, double percentUsed,
                             boolean overspent, int daysRemaining, double allocated, double unallocated,
                             List<CategoryStatus> categories, String notice) {}

    private final FinanceStore finance = new FinanceStore();

    public BudgetView getBudget(int userId, YearMonth month, LocalDate today) throws SQLException {
        double budget;
        Map<String, Double> categoryBudgets;
        String notice;
        try (Connection con = Database.getConnection()) {
            budget = readLimit(con, userId, month);
            categoryBudgets = readCategoryBudgets(con, userId, month);
            List<String> notices = Database.query(con,
                    "SELECT COALESCE(notice, '') FROM month_setup WHERE user_id = ? AND month = ?",
                    rs -> rs.getString(1), userId, month.toString());
            notice = notices.isEmpty() || notices.get(0).isEmpty() ? null : notices.get(0);
        }

        List<CategoryStatus> categories = new ArrayList<>();
        finance.getCategoryTotals(userId, month).forEach((category, spent) ->
                categories.add(categoryStatus(category, spent, categoryBudgets.get(category))));

        double spent = finance.getMonthSpent(userId, month);
        double remaining = Money.round(budget - spent);
        double allocated = total(categoryBudgets);
        return new BudgetView(month.toString(), budget, spent, remaining, Money.percent(spent, budget),
                budget > 0 && remaining < 0, BudgetCoach.daysRemaining(month, today),
                allocated, Money.round(budget - allocated), categories, notice);
    }

    private CategoryStatus categoryStatus(String category, double spent, Double budget) {
        if (budget == null) return new CategoryStatus(category, spent, null, null, "OK");
        double percent = Money.percent(spent, budget);
        String level = percent >= 90 ? "HIGH" : percent >= 80 ? "WARN" : "OK";
        return new CategoryStatus(category, spent, budget, percent, level);
    }

    /** Returns an error message, or null when the limit was saved. */
    public String saveLimit(int userId, YearMonth month, double amount) throws SQLException {
        String error = Money.validate("Budget limit", amount);
        if (error != null) return error;
        return Database.transaction(con -> {
            double allocated = total(readCategoryBudgets(con, userId, month));
            if (Money.round(amount) < allocated) {
                return "The limit cannot be lower than your category budgets, which total "
                        + Money.text(allocated) + ". Lower those first.";
            }
            writeLimit(con, userId, month, amount);
            return null;
        });
    }

    /** Replaces all category budgets for the month. Returns an error message, or null when saved. */
    public String saveCategoryBudgets(int userId, YearMonth month, Map<String, Double> amounts) throws SQLException {
        if (amounts == null) return "Invalid request body.";
        Map<String, Double> cleaned = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : amounts.entrySet()) {
            String error = FinanceStore.validateCategory(entry.getKey());
            if (error != null) return error;
            if (entry.getValue() == null) continue; // left empty: no budget for this category
            error = Money.validate(entry.getKey() + " budget", entry.getValue());
            if (error != null) return error;
            cleaned.put(entry.getKey(), Money.round(entry.getValue()));
        }
        double newTotal = total(cleaned);
        return Database.transaction(con -> {
            double limit = readLimit(con, userId, month);
            if (limit == 0 && !cleaned.isEmpty()) return "Set a monthly limit first.";
            if (newTotal > limit) {
                return "Category budgets total " + Money.text(newTotal) + ", which is more than the monthly limit of "
                        + Money.text(limit) + ".";
            }
            Database.update(con, "DELETE FROM category_budgets WHERE user_id = ? AND month = ?",
                    userId, month.toString());
            writeCategoryBudgets(con, userId, month, cleaned);
            Database.update(con, "UPDATE month_setup SET notice = NULL WHERE user_id = ? AND month = ?",
                    userId, month.toString());
            return null;
        });
    }

    /**
     * Prepares the current month the first time it is used: with Auto-Reset on, creates the budget from the
     * default target and copies last month's category budgets. Does nothing when called again.
     */
    public void prepareMonth(int userId, YearMonth month) throws SQLException {
        String key = month.toString();
        if (!Database.query("SELECT 1 FROM month_setup WHERE user_id = ? AND month = ?",
                rs -> 1, userId, key).isEmpty()) {
            return;
        }
        SettingsStore.Preferences preferences = new SettingsStore().getPreferences(userId);
        Database.transaction(con -> {
            int added = Database.update(con, "INSERT OR IGNORE INTO month_setup (user_id, month) VALUES (?, ?)",
                    userId, key);
            if (added == 0) return null; // another request prepared it first
            if (!preferences.autoReset() || preferences.defaultBudget() == null
                    || readLimit(con, userId, month) > 0) {
                return null;
            }
            double limit = preferences.defaultBudget();
            writeLimit(con, userId, month, limit);

            Map<String, Double> previous = readCategoryBudgets(con, userId, month.minusMonths(1));
            if (total(previous) <= limit) {
                writeCategoryBudgets(con, userId, month, previous);
            } else {
                Database.update(con, "UPDATE month_setup SET notice = ? WHERE user_id = ? AND month = ?",
                        "Last month's category budgets were not copied. They total " + Money.text(total(previous))
                                + ", which is more than this month's limit of " + Money.text(limit) + ".",
                        userId, key);
            }
            return null;
        });
    }

    private double readLimit(Connection con, int userId, YearMonth month) throws SQLException {
        List<Double> rows = Database.query(con, "SELECT amount FROM budgets WHERE user_id = ? AND month = ?",
                rs -> rs.getDouble(1), userId, month.toString());
        return rows.isEmpty() ? 0 : rows.get(0);
    }

    private void writeLimit(Connection con, int userId, YearMonth month, double amount) throws SQLException {
        Database.update(con, "INSERT INTO budgets (user_id, month, amount) VALUES (?, ?, ?) "
                        + "ON CONFLICT(user_id, month) DO UPDATE SET amount = excluded.amount",
                userId, month.toString(), Money.round(amount));
    }

    private Map<String, Double> readCategoryBudgets(Connection con, int userId, YearMonth month) throws SQLException {
        Map<String, Double> budgets = new LinkedHashMap<>();
        Database.query(con, "SELECT category, amount FROM category_budgets WHERE user_id = ? AND month = ?",
                rs -> budgets.put(rs.getString("category"), rs.getDouble("amount")), userId, month.toString());
        return budgets;
    }

    private void writeCategoryBudgets(Connection con, int userId, YearMonth month, Map<String, Double> budgets)
            throws SQLException {
        for (Map.Entry<String, Double> entry : budgets.entrySet()) {
            Database.update(con, "INSERT INTO category_budgets (user_id, month, category, amount) VALUES (?, ?, ?, ?)",
                    userId, month.toString(), entry.getKey(), entry.getValue());
        }
    }

    private static double total(Map<String, Double> amounts) {
        return Money.round(amounts.values().stream().mapToDouble(Double::doubleValue).sum());
    }
}
