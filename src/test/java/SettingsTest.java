import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingsTest {

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    private final SettingsStore store = new SettingsStore();
    private final AuthStore auth = new AuthStore();
    private int user;
    private int other;

    @BeforeEach
    void setUp() throws Exception {
        TestDatabase.create();
        user = TestDatabase.addUser("a@b.co");
        other = TestDatabase.addUser("b@b.co");
    }

    @Test
    void profile() throws Exception {
        assertNull(store.saveProfile(user, new SettingsStore.Profile(" Lin ", "NEW@b.co", "S1", null)));
        assertEquals(new SettingsStore.Profile("Lin", "new@b.co", "S1", ""), store.getProfile(user));
        assertNotNull(store.saveProfile(user, new SettingsStore.Profile("Lin", "B@b.co", "", "")));
        assertNotNull(store.saveProfile(user, new SettingsStore.Profile("", "c@b.co", "", "")));
        assertNotNull(store.saveProfile(user, new SettingsStore.Profile("Lin", "nope", "", "")));
    }

    @Test
    void preferencesAndAlertsDoNotOverwriteEachOther() throws Exception {
        assertEquals(new SettingsStore.Preferences("NTD", null, 85, true), store.getPreferences(user));
        var preferences = new SettingsStore.Preferences("PHP", 8000.0, 90, false);
        var alerts = new SettingsStore.Alerts(false, true, false, true);
        assertNull(store.savePreferences(user, preferences));
        store.saveAlerts(user, alerts);
        store.saveProfile(user, new SettingsStore.Profile("Lin", "a@b.co", "S1", "NTU"));
        assertEquals(preferences, store.getPreferences(user));
        assertEquals(alerts, store.getAlerts(user));
        assertNotNull(store.savePreferences(user, new SettingsStore.Preferences(null, null, 85, true)));
        assertNotNull(store.savePreferences(user, new SettingsStore.Preferences("NTD", -1.0, 85, true)));
        assertNotNull(store.savePreferences(user, new SettingsStore.Preferences("NTD", null, 5, true)));
    }

    @Test
    void changingThePasswordSignsOutOtherDevices() throws Exception {
        SessionStore sessions = new SessionStore();
        String here = sessions.create(user, false);
        String elsewhere = sessions.create(user, true);
        AuthStore.UserProfile profile = sessions.findUser(here);
        assertNotNull(auth.changePassword(profile, "wrong", "secret2"));
        assertNotNull(auth.changePassword(profile, "secret1", "abc"));
        assertNull(auth.changePassword(profile, "secret1", "secret2"));
        sessions.deleteOthers(user, here);
        assertNotNull(sessions.findUser(here));
        assertNull(sessions.findUser(elsewhere));
        assertNull(auth.authenticate(new AuthStore.LoginRequest("a@b.co", "secret1", false)));
        assertNotNull(auth.authenticate(new AuthStore.LoginRequest("a@b.co", "secret2", false)));
    }

    @Test
    void deletingRecordsOnlyTouchesOneStudent() throws Exception {
        FinanceStore finance = new FinanceStore();
        BudgetStore budgets = new BudgetStore();
        RecurringStore recurring = new RecurringStore();
        store.savePreferences(user, new SettingsStore.Preferences("NTD", 8000.0, 85, true));
        for (int id : List.of(user, other)) {
            finance.addExpense(id, new FinanceStore.Expense(null, "2026-12-01", null, "Food", "x", 5, false), LocalTime.NOON);
            budgets.saveLimit(id, DEC, 1000);
            budgets.saveCategoryBudgets(id, DEC, Map.of("Food", 100.0));
            recurring.add(id, new RecurringStore.ItemRequest("Rent", "Others", 9, "MONTHLY", 5, null, true), TODAY);
        }
        recurring.logDue(TODAY);
        store.deleteRecords(user, DEC);
        budgets.prepareMonth(user, DEC);
        assertEquals(0, finance.findExpenses(user, null, null, null).size());
        assertEquals(0, budgets.getBudget(user, DEC, TODAY).budget());
        assertEquals(0, recurring.overview(user, TODAY).items().size());
        assertEquals(8000, store.getPreferences(user).defaultBudget());
        assertEquals(2, finance.findExpenses(other, null, null, null).size());
        assertEquals(100, budgets.getBudget(other, DEC, TODAY).allocated());
        assertEquals("LOGGED", recurring.overview(other, TODAY).items().get(0).status());
    }

    @Test
    void ratesCoverEveryCurrency() throws Exception {
        assertTrue(store.getRates(user).perNtd().keySet().containsAll(List.of("PHP", "USD", "EUR")));
    }

    @Test
    void csvIsSafeAndKeepsChinese() {
        String csv = CsvWriter.write(List.of(
                new FinanceStore.Expense(1, "2026-12-01", null, "Food", "珍珠奶茶, \"large\"", 12345678.5, false),
                new FinanceStore.Expense(2, "2026-12-01", "09:05", "Food", "=1+1", 5, false)));
        assertEquals("\uFEFFDate,Time,Category,Description,Amount (NTD)\r\n"
                + "\"2026-12-01\",,\"Food\",\"珍珠奶茶, \"\"large\"\"\",12345678.5\r\n"
                + "\"2026-12-01\",\"09:05\",\"Food\",\"'=1+1\",5.0\r\n", csv);
    }
}
