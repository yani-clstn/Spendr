import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatabaseTest {

    @BeforeEach
    void setUp() throws Exception {
        TestDatabase.useEmptyFile();
    }

    /** The structure used before the redesign. */
    private void createPreviousVersion() throws SQLException {
        Database.update("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + "email TEXT NOT NULL UNIQUE, password_hash TEXT NOT NULL, salt TEXT NOT NULL,"
                + "created_at TEXT NOT NULL, is_guest INTEGER NOT NULL DEFAULT 0)");
        Database.update("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT, expense_date TEXT NOT NULL,"
                + "category TEXT NOT NULL, description TEXT NOT NULL, amount REAL NOT NULL, user_id INTEGER)");
        Database.update("CREATE TABLE budgets (id INTEGER PRIMARY KEY AUTOINCREMENT, month TEXT NOT NULL,"
                + "amount REAL NOT NULL, user_id INTEGER, UNIQUE(user_id, month))");
        for (int id = 1; id <= 2; id++) {
            Database.update("INSERT INTO users VALUES (?, 'A', ?, 'h', 's', 't', 0)", id, "u" + id);
            Database.update("INSERT INTO expenses VALUES (?, '2026-12-01', 'Food', 'Lunch', ?, ?)", id, 100.5 * id, id);
            Database.update("INSERT INTO budgets VALUES (?, '2026-12', 5000, ?)", id, id);
        }
    }

    private double total(int userId) throws SQLException {
        return Database.query("SELECT SUM(amount) FROM expenses WHERE user_id = ?", rs -> rs.getDouble(1), userId).get(0);
    }

    @Test
    void upgradeKeepsEveryRecordAndCanRunTwice() throws Exception {
        createPreviousVersion();
        Database.init();
        Database.init();
        assertEquals(100.5, total(1));
        assertEquals(201.0, total(2));
        assertEquals(2, Database.query("SELECT 1 FROM budgets", rs -> 1).size());
        assertEquals(1, Database.query("SELECT 1 FROM expenses WHERE id = 1 AND expense_time IS NULL", rs -> 1).size());
    }

    @Test
    void oldestVersionGivesSharedRecordsToTheFirstAccount() throws Exception {
        Database.update("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT, expense_date TEXT NOT NULL,"
                + "category TEXT NOT NULL, description TEXT NOT NULL, amount REAL NOT NULL)");
        Database.update("CREATE TABLE budgets (id INTEGER PRIMARY KEY AUTOINCREMENT, month TEXT NOT NULL UNIQUE,"
                + "amount REAL NOT NULL)");
        Database.update("INSERT INTO expenses VALUES (1, '2026-12-01', 'Food', 'Lunch', 80)");
        Database.init();
        int first = TestDatabase.addUser("first@b.co");
        TestDatabase.addUser("second@b.co");
        assertEquals(80, total(first));
    }

    @Test
    void failedUpgradeChangesNothing() throws Exception {
        createPreviousVersion();
        // A view with this name makes the index step fail after the columns are added
        Database.update("CREATE VIEW idx_expenses_user_date AS SELECT 1");
        assertThrows(SQLException.class, Database::init);
        List<String> columns = Database.query("PRAGMA table_info(expenses)", rs -> rs.getString("name"));
        assertFalse(columns.contains("expense_time"));
        assertEquals(100.5, total(1));
    }
}
