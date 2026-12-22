import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FinanceStore {

    public record Expense(Integer id, String expenseDate, String category,
                          String description, double amount) {}

    public record Budget(Integer id, String month, double amount) {}

    public record BudgetSummary(String month, double budget, double spent,
                                double remaining, boolean overspent) {}

    public record CategorySummary(String category, double total, double sharePercent) {}

    public static final List<String> CATEGORIES = List.of(
            "Food", "Transportation", "School", "Shopping", "Entertainment", "Others"
    );

    public String validateExpense(Expense e) {
        if (e == null) return "Invalid request body.";
        try {
            LocalDate.parse(e.expenseDate());
        } catch (Exception ex) {
            return "Invalid date. Use YYYY-MM-DD.";
        }
        if (e.category() == null || e.category().isBlank()) return "Category is required.";
        if (!CATEGORIES.contains(e.category())) return "Unknown category.";
        if (e.description() == null || e.description().isBlank()) return "Description is required.";
        return Money.validate("Amount", e.amount());
    }

    public boolean isValidMonth(String month) {
        if (month == null || !month.matches("\\d{4}-\\d{2}")) return false;
        try {
            YearMonth.parse(month);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public void addExpense(int userId, Expense e) throws SQLException {
        String sql = "INSERT INTO expenses (expense_date, category, description, amount, user_id) VALUES (?, ?, ?, ?, ?)";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, e.expenseDate());
            ps.setString(2, e.category());
            ps.setString(3, e.description().trim());
            ps.setDouble(4, Money.round(e.amount()));
            ps.setInt(5, userId);
            ps.executeUpdate();
        }
    }

    public List<Expense> listExpenses(int userId, String category) throws SQLException {
        boolean filterByCategory = category != null && !category.isBlank();
        String sql = "SELECT * FROM expenses WHERE user_id = ? "
                + (filterByCategory ? "AND category = ? " : "")
                + "ORDER BY expense_date DESC, id DESC";

        List<Expense> list = new ArrayList<>();
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (filterByCategory) {
                ps.setString(2, category);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Expense(
                            rs.getInt("id"),
                            rs.getString("expense_date"),
                            rs.getString("category"),
                            rs.getString("description"),
                            rs.getDouble("amount")));
                }
            }
        }
        return list;
    }

    public double getTotalSpent(int userId) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE user_id = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Money.round(rs.getDouble(1)) : 0.0;
            }
        }
    }

    /** Returns false if this user has no expense with that id. */
    public boolean deleteExpense(int userId, int id) throws SQLException {
        String sql = "DELETE FROM expenses WHERE id = ? AND user_id = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public BudgetSummary upsertBudget(int userId, String month, double amount) throws SQLException {
        String sql = "INSERT INTO budgets (month, amount, user_id) VALUES (?, ?, ?) "
                + "ON CONFLICT(user_id, month) DO UPDATE SET amount = excluded.amount";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, month);
            ps.setDouble(2, Money.round(amount));
            ps.setInt(3, userId);
            ps.executeUpdate();
        }
        return getBudgetSummary(userId, month);
    }

    public BudgetSummary getBudgetSummary(int userId, String month) throws SQLException {
        double budgetAmount = 0.0;
        String budgetSql = "SELECT amount FROM budgets WHERE month = ? AND user_id = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(budgetSql)) {
            ps.setString(1, month);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    budgetAmount = rs.getDouble("amount");
                }
            }
        }

        double spentAmount = getMonthSpentThrough(userId, month, YearMonth.parse(month).atEndOfMonth());
        double remaining = Money.round(budgetAmount - spentAmount);
        return new BudgetSummary(month, budgetAmount, spentAmount, remaining, remaining < 0);
    }

    /** Total of the month's expenses dated on or before lastDate. */
    public double getMonthSpentThrough(int userId, String month, LocalDate lastDate) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM expenses "
                + "WHERE user_id = ? AND substr(expense_date, 1, 7) = ? AND expense_date <= ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, month);
            ps.setString(3, lastDate.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Money.round(rs.getDouble(1)) : 0.0;
            }
        }
    }

    /** Date of the latest expense on or before lastDate, in any month, or null if there is none. */
    public LocalDate getLastExpenseDate(int userId, LocalDate lastDate) throws SQLException {
        String sql = "SELECT MAX(expense_date) FROM expenses WHERE user_id = ? AND expense_date <= ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, lastDate.toString());
            try (ResultSet rs = ps.executeQuery()) {
                String date = rs.next() ? rs.getString(1) : null;
                return date == null ? null : LocalDate.parse(date);
            }
        }
    }

    public List<CategorySummary> getCategoryBreakdown(int userId, String month) throws SQLException {
        Map<String, Double> totalsByCategory = new HashMap<>();
        for (String cat : CATEGORIES) {
            totalsByCategory.put(cat, 0.0);
        }

        String sql = "SELECT category, COALESCE(SUM(amount), 0) AS cat_total "
                + "FROM expenses WHERE substr(expense_date, 1, 7) = ? AND user_id = ? "
                + "GROUP BY category";

        double monthTotal = 0.0;
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, month);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String cat = rs.getString("category");
                    double catTotal = rs.getDouble("cat_total");
                    monthTotal += catTotal;
                    if (totalsByCategory.containsKey(cat)) {
                        totalsByCategory.put(cat, catTotal);
                    } else {
                        totalsByCategory.put("Others", totalsByCategory.get("Others") + catTotal);
                    }
                }
            }
        }

        List<CategorySummary> result = new ArrayList<>();
        for (String cat : CATEGORIES) {
            double total = totalsByCategory.getOrDefault(cat, 0.0);
            double share = (monthTotal > 0) ? (total / monthTotal) * 100.0 : 0.0;
            double roundedTotal = Money.round(total);
            double roundedShare = Math.round(share * 10.0) / 10.0;
            result.add(new CategorySummary(cat, roundedTotal, roundedShare));
        }
        return result;
    }
}
