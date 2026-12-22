import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.sqlite.SQLiteConfig;

public class Database {

    public interface RowReader<T> {
        T read(ResultSet rs) throws SQLException;
    }

    public interface Work<T> {
        T run(Connection con) throws SQLException;
    }

    public static Connection getConnection() throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        // Transactions lock the database when they start, so two of them cannot block each other halfway
        config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        // Tests set spendr.db to a temporary file
        String file = System.getProperty("spendr.db", "expenses.db");
        return DriverManager.getConnection("jdbc:sqlite:" + file, config.toProperties());
    }

    /** Runs the work completely or not at all. */
    public static <T> T transaction(Work<T> work) throws SQLException {
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try {
                T result = work.run(con);
                con.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                con.rollback();
                throw ex;
            }
        }
    }

    public static <T> List<T> query(Connection con, String sql, RowReader<T> reader, Object... values)
            throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            setValues(ps, values);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(reader.read(rs));
                }
                return rows;
            }
        }
    }

    public static <T> List<T> query(String sql, RowReader<T> reader, Object... values) throws SQLException {
        try (Connection con = getConnection()) {
            return query(con, sql, reader, values);
        }
    }

    /** Returns the number of rows changed. */
    public static int update(Connection con, String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            setValues(ps, values);
            return ps.executeUpdate();
        }
    }

    public static int update(String sql, Object... values) throws SQLException {
        try (Connection con = getConnection()) {
            return update(con, sql, values);
        }
    }

    /** Runs an INSERT and returns the new row's id. */
    public static int insert(Connection con, String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setValues(ps, values);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("The new row has no id.");
                return keys.getInt(1);
            }
        }
    }

    private static void setValues(PreparedStatement ps, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            ps.setObject(i + 1, values[i]);
        }
    }

    public static void init() throws SQLException {
        // One transaction, so a failed upgrade leaves an older database unchanged
        transaction(con -> {
            try (Statement st = con.createStatement()) {
                createTables(st);
                upgradeOldTables(con, st);
                giveOldRecordsToFirstAccount(con);
                saveCurrencyRates(con);
            }
            return null;
        });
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

        st.execute("CREATE TABLE IF NOT EXISTS settings ("
                + "user_id INTEGER PRIMARY KEY REFERENCES users(id),"
                + "student_id TEXT NOT NULL DEFAULT '',"
                + "school TEXT NOT NULL DEFAULT '',"
                + "display_currency TEXT NOT NULL DEFAULT 'NTD',"
                + "default_budget REAL,"
                + "alert_threshold INTEGER NOT NULL DEFAULT 85,"
                + "auto_reset INTEGER NOT NULL DEFAULT 1,"
                + "alert_daily INTEGER NOT NULL DEFAULT 1,"
                + "alert_overspend INTEGER NOT NULL DEFAULT 1,"
                + "alert_streak INTEGER NOT NULL DEFAULT 1,"
                + "alert_autolog INTEGER NOT NULL DEFAULT 1)");

        st.execute("CREATE TABLE IF NOT EXISTS expenses ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "expense_date TEXT NOT NULL,"
                + "category TEXT NOT NULL,"
                + "description TEXT NOT NULL,"
                + "amount REAL NOT NULL,"
                + "user_id INTEGER REFERENCES users(id),"
                + "expense_time TEXT,"
                + "recurring_id INTEGER REFERENCES recurring_items(id))");

        st.execute(budgetsTable("budgets"));

        st.execute("CREATE TABLE IF NOT EXISTS category_budgets ("
                + "user_id INTEGER NOT NULL REFERENCES users(id),"
                + "month TEXT NOT NULL,"
                + "category TEXT NOT NULL,"
                + "amount REAL NOT NULL,"
                + "PRIMARY KEY (user_id, month, category))");

        st.execute("CREATE TABLE IF NOT EXISTS month_setup ("
                + "user_id INTEGER NOT NULL REFERENCES users(id),"
                + "month TEXT NOT NULL,"
                + "notice TEXT,"
                + "PRIMARY KEY (user_id, month))");

        st.execute("CREATE TABLE IF NOT EXISTS recurring_items ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL REFERENCES users(id),"
                + "name TEXT NOT NULL,"
                + "category TEXT NOT NULL,"
                + "amount REAL NOT NULL,"
                + "frequency TEXT NOT NULL,"
                + "due_day INTEGER NOT NULL,"
                + "due_month INTEGER,"
                + "auto_log INTEGER NOT NULL,"
                + "auto_log_from TEXT,"
                + "created_on TEXT NOT NULL)");

        st.execute("CREATE TABLE IF NOT EXISTS recurring_logs ("
                + "recurring_id INTEGER NOT NULL REFERENCES recurring_items(id),"
                + "due_date TEXT NOT NULL,"
                + "expense_id INTEGER,"
                + "PRIMARY KEY (recurring_id, due_date))");

        st.execute("CREATE TABLE IF NOT EXISTS currency_rates ("
                + "code TEXT PRIMARY KEY,"
                + "per_ntd REAL NOT NULL,"
                + "updated_on TEXT NOT NULL)");
    }

    /**
     * Approximate rates for display, updated by hand: change the numbers and the date together.
     * Sources: Central Bank of the R.O.C. (USD) and European Central Bank (EUR and PHP, through USD).
     */
    private static void saveCurrencyRates(Connection con) throws SQLException {
        String updatedOn = "2026-12-18";
        Map<String, Double> perNtd = Map.of("USD", 0.03021, "EUR", 0.02822, "PHP", 1.937);
        for (Map.Entry<String, Double> rate : perNtd.entrySet()) {
            update(con, "INSERT INTO currency_rates (code, per_ntd, updated_on) VALUES (?, ?, ?) "
                            + "ON CONFLICT(code) DO UPDATE SET per_ntd = excluded.per_ntd, "
                            + "updated_on = excluded.updated_on WHERE excluded.updated_on > currency_rates.updated_on",
                    rate.getKey(), rate.getValue(), updatedOn);
        }
    }

    private static String budgetsTable(String tableName) {
        return "CREATE TABLE IF NOT EXISTS " + tableName + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "month TEXT NOT NULL,"
                + "amount REAL NOT NULL,"
                + "user_id INTEGER REFERENCES users(id),"
                + "UNIQUE(user_id, month))";
    }

    /** Adds what older databases are missing. */
    private static void upgradeOldTables(Connection con, Statement st) throws SQLException {
        if (!hasColumn(con, "users", "is_guest")) {
            st.execute("ALTER TABLE users ADD COLUMN is_guest INTEGER NOT NULL DEFAULT 0");
        }
        if (!hasColumn(con, "expenses", "user_id")) {
            st.execute("ALTER TABLE expenses ADD COLUMN user_id INTEGER REFERENCES users(id)");
        }
        if (!hasColumn(con, "expenses", "expense_time")) {
            st.execute("ALTER TABLE expenses ADD COLUMN expense_time TEXT");
        }
        if (!hasColumn(con, "expenses", "recurring_id")) {
            st.execute("ALTER TABLE expenses ADD COLUMN recurring_id INTEGER REFERENCES recurring_items(id)");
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
        return query(con, "PRAGMA table_info(" + table + ")", rs -> rs.getString("name")).contains(column);
    }

    private static void giveOldRecordsToFirstAccount(Connection con) throws SQLException {
        List<Integer> ids = query(con, "SELECT id FROM users WHERE is_guest = 0 ORDER BY id LIMIT 1",
                rs -> rs.getInt("id"));
        if (!ids.isEmpty()) {
            claimOldRecords(con, ids.get(0));
        }
    }

    /** Gives records that have no owner to one account. Does nothing once they are claimed. */
    public static void claimOldRecords(Connection con, int userId) throws SQLException {
        update(con, "UPDATE expenses SET user_id = ? WHERE user_id IS NULL", userId);
        // If the account already has a budget for a month, keep that one
        update(con, "UPDATE OR IGNORE budgets SET user_id = ? WHERE user_id IS NULL", userId);
        update(con, "DELETE FROM budgets WHERE user_id IS NULL");
    }
}
