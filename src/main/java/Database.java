import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {
    public static final String DB_URL = "jdbc:sqlite:expenses.db";

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    public static void init() throws SQLException {
        try (Connection con = getConnection();
             Statement st = con.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS expenses ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "expense_date TEXT NOT NULL,"
                    + "category TEXT NOT NULL,"
                    + "description TEXT NOT NULL,"
                    + "amount REAL NOT NULL)");

            st.execute("CREATE TABLE IF NOT EXISTS budgets ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "month TEXT NOT NULL UNIQUE,"
                    + "amount REAL NOT NULL)");

            System.out.println("Database ready.");
        }
    }
}