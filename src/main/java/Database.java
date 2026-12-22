import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {
    public static final String DB_URL = "jdbc:sqlite:expenses.db";

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    public static void init() throws SQLException {
        try (Connection con = getConnection()) {
            // One transaction, so a failed upgrade leaves an older database unchanged
            con.setAutoCommit(false);
            try (Statement st = con.createStatement()) {
                createTables(st);
                upgradeOldTables(con, st);
                giveOldRecordsToFirstAccount(con, st);
                con.commit();
            } catch (SQLException ex) {
                con.rollback();
                throw ex;
            }
        }
        System.out.println("Database ready.");
    }

    private static void createTables(Statement st) throws SQLException {
        st.execute("CREATE TABLE IF NOT EXISTS users ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "email TEXT NOT NULL UNIQUE,"
                + "password_hash TEXT NOT NULL,"
                + "salt TEXT NOT NULL,"
                + "created_at TEXT NOT NULL,"
                + "is_guest INTEGER NOT NULL DEFAULT 0)");

        st.execute("CREATE TABLE IF NOT EXISTS sessions ("
                + "token_hash TEXT PRIMARY KEY,"
                + "user_id INTEGER NOT NULL REFERENCES users(id),"
                + "expires_at INTEGER NOT NULL)");

        st.execute("CREATE TABLE IF NOT EXISTS expenses ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "expense_date TEXT NOT NULL,"
                + "category TEXT NOT NULL,"
                + "description TEXT NOT NULL,"
                + "amount REAL NOT NULL,"
                + "user_id INTEGER REFERENCES users(id))");

        st.execute(budgetsTable("budgets"));
    }

    private static String budgetsTable(String tableName) {
        return "CREATE TABLE IF NOT EXISTS " + tableName + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "month TEXT NOT NULL,"
                + "amount REAL NOT NULL,"
                + "user_id INTEGER REFERENCES users(id),"
                + "UNIQUE(user_id, month))";
    }

    /** Databases created before accounts were separated have no user_id columns. */
    private static void upgradeOldTables(Connection con, Statement st) throws SQLException {
        if (!hasColumn(con, "users", "is_guest")) {
            st.execute("ALTER TABLE users ADD COLUMN is_guest INTEGER NOT NULL DEFAULT 0");
        }
        if (!hasColumn(con, "expenses", "user_id")) {
            st.execute("ALTER TABLE expenses ADD COLUMN user_id INTEGER REFERENCES users(id)");
        }
        if (!hasColumn(con, "budgets", "user_id")) {
            // SQLite cannot drop the old UNIQUE(month) rule, so the table is rebuilt
            st.execute(budgetsTable("budgets_new"));
            st.execute("INSERT INTO budgets_new (id, month, amount) SELECT id, month, amount FROM budgets");
            st.execute("DROP TABLE budgets");
            st.execute("ALTER TABLE budgets_new RENAME TO budgets");
        }
        st.execute("CREATE INDEX IF NOT EXISTS idx_expenses_user_date ON expenses(user_id, expense_date)");
    }

    private static boolean hasColumn(Connection con, String table, String column) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (rs.getString("name").equals(column)) return true;
            }
            return false;
        }
    }

    private static void giveOldRecordsToFirstAccount(Connection con, Statement st) throws SQLException {
        int firstAccountId = 0;
        try (ResultSet rs = st.executeQuery("SELECT id FROM users WHERE is_guest = 0 ORDER BY id LIMIT 1")) {
            if (rs.next()) firstAccountId = rs.getInt("id");
        }
        if (firstAccountId > 0) {
            claimOldRecords(con, firstAccountId);
        }
    }

    /** Gives records that have no owner to one account. Does nothing once they are claimed. */
    public static void claimOldRecords(Connection con, int userId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE expenses SET user_id = ? WHERE user_id IS NULL")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
        // If the account already has a budget for a month, keep that one
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE OR IGNORE budgets SET user_id = ? WHERE user_id IS NULL")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
        try (Statement st = con.createStatement()) {
            st.executeUpdate("DELETE FROM budgets WHERE user_id IS NULL");
        }
    }
}
