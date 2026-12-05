import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import java.sql.*;
import java.util.Map;

public class Main {
    public static void main(String[] args) throws Exception {
        createDatabase();

        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public", Location.CLASSPATH);
        }).start(7070);

        app.get("/api/health", ctx -> ctx.json(Map.of("status", "ok")));
    }

    private static void createDatabase() throws SQLException {
        try (Connection con = DriverManager.getConnection("jdbc:sqlite:expenses.db");
             Statement st = con.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS expenses ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "expense_date TEXT NOT NULL,"
                    + "category TEXT NOT NULL,"
                    + "description TEXT NOT NULL,"
                    + "amount REAL NOT NULL)");
            System.out.println("Database ready.");
        }
    }
}