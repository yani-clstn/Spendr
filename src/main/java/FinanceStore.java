import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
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

    public String validateExpense(Expense e) {
        if (e == null) return "Invalid request body.";
        try {
            LocalDate.parse(e.expenseDate());
        } catch (Exception ex) {
            return "Invalid date. Use YYYY-MM-DD.";
        }
        if (e.category() == null || e.category().isBlank()) return "Category is required.";
        if (e.description() == null || e.description().isBlank()) return "Description is required.";
        if (!Double.isFinite(e.amount()) || e.amount() <= 0) return "Amount must be greater than 0.";
        return null;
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

    public void addExpense(Expense e) throws SQLException {
        String sql = "INSERT INTO expenses (expense_date, category, description, amount) VALUES (?, ?, ?, ?)";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, e.expenseDate());
            ps.setString(2, e.category());
            ps.setString(3, e.description().trim());
            ps.setDouble(4, e.amount());
            ps.executeUpdate();
        }
    }

    public List<Expense> listExpenses(String category) throws SQLException {
        boolean filterByCategory = category != null && !category.isBlank();
        String sql = "SELECT * FROM expenses "
                + (filterByCategory ? "WHERE category = ? " : "")
                + "ORDER BY expense_date DESC, id DESC";

        List<Expense> list = new ArrayList<>();
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (filterByCategory) {
                ps.setString(1, category);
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

    public double getTotalSpent() throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM expenses";
        try (Connection con = Database.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getDouble(1) : 0.0;
        }
    }

    public void deleteExpense(int id) throws SQLException {
        String sql = "DELETE FROM expenses WHERE id = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public BudgetSummary upsertBudget(String month, double amount) throws SQLException {
        String sql = "INSERT INTO budgets (month, amount) VALUES (?, ?) "
                + "ON CONFLICT(month) DO UPDATE SET amount = excluded.amount";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, month);
            ps.setDouble(2, amount);
            ps.executeUpdate();
        }
        return getBudgetSummary(month);
    }

    public BudgetSummary getBudgetSummary(String month) throws SQLException {
        double budgetAmount = 0.0;
        String budgetSql = "SELECT amount FROM budgets WHERE month = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(budgetSql)) {
            ps.setString(1, month);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    budgetAmount = rs.getDouble("amount");
                }
            }
        }

        double spentAmount = 0.0;
        String spentSql = "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE substr(expense_date, 1, 7) = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(spentSql)) {
            ps.setString(1, month);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    spentAmount = rs.getDouble(1);
                }
            }
        }

        double remaining = budgetAmount - spentAmount;
        return new BudgetSummary(month, budgetAmount, spentAmount, remaining, remaining < 0);
    }

    public Map<LocalDate, Double> getDailyTotals(String month) throws SQLException {
        String sql = "SELECT expense_date, COALESCE(SUM(amount), 0) AS day_total "
                + "FROM expenses WHERE substr(expense_date, 1, 7) = ? "
                + "GROUP BY expense_date";
        Map<LocalDate, Double> map = new HashMap<>();
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, month);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDate date = LocalDate.parse(rs.getString("expense_date"));
                    map.put(date, rs.getDouble("day_total"));
                }
            }
        }
        return map;
    }

    public List<CategorySummary> getCategoryBreakdown(String month) throws SQLException {
        List<String> categories = List.of(
                "Food", "Transportation", "School", "Shopping", "Entertainment", "Others"
        );

        Map<String, Double> totalsByCategory = new HashMap<>();
        for (String cat : categories) {
            totalsByCategory.put(cat, 0.0);
        }

        String sql = "SELECT category, COALESCE(SUM(amount), 0) AS cat_total "
                + "FROM expenses WHERE substr(expense_date, 1, 7) = ? "
                + "GROUP BY category";

        double monthTotal = 0.0;
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, month);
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
        for (String cat : categories) {
            double total = totalsByCategory.getOrDefault(cat, 0.0);
            double share = (monthTotal > 0) ? (total / monthTotal) * 100.0 : 0.0;
            double roundedTotal = Math.round(total * 100.0) / 100.0;
            double roundedShare = Math.round(share * 10.0) / 10.0;
            result.add(new CategorySummary(cat, roundedTotal, roundedShare));
        }
        return result;
    }
}