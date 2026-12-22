import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BudgetStoreTest {

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    private final BudgetStore store = new BudgetStore();
    private final SettingsStore settings = new SettingsStore();
    private int user;

    @BeforeEach
    void setUp() throws Exception {
        TestDatabase.create();
        user = TestDatabase.addUser("a@b.co");
    }

    private void preferences(Double defaultBudget, boolean autoReset) throws Exception {
        assertNull(settings.savePreferences(user, new SettingsStore.Preferences("NTD", defaultBudget, 85, autoReset)));
    }

    private BudgetStore.BudgetView january() throws Exception {
        store.prepareMonth(user, JAN);
        return store.getBudget(user, JAN, LocalDate.of(2027, 1, 1));
    }

    @Test
    void categoryBudgetsMustFitTheLimit() throws Exception {
        assertNotNull(store.saveCategoryBudgets(user, DEC, Map.of("Food", 10.0)), "needs a limit first");
        assertNull(store.saveLimit(user, DEC, 1000));
        assertNull(store.saveCategoryBudgets(user, DEC, Map.of("Food", 600.0, "School", 400.0)));
        assertNotNull(store.saveCategoryBudgets(user, DEC, Map.of("Food", 600.0, "School", 400.01)));
        assertNotNull(store.saveCategoryBudgets(user, DEC, Map.of("Food", -1.0)));
        assertNotNull(store.saveCategoryBudgets(user, DEC, Map.of("Banana", 1.0)));
        assertEquals(1000, store.getBudget(user, DEC, TODAY).allocated(), "failed saves change nothing");
        assertNotNull(store.saveLimit(user, DEC, 999));
        assertNull(store.saveLimit(user, DEC, 1500));
        assertEquals(500, store.getBudget(user, DEC, TODAY).unallocated());

        Map<String, Double> onlyFood = new HashMap<>();
        onlyFood.put("Food", 600.0);
        onlyFood.put("School", null);
        assertNull(store.saveCategoryBudgets(user, DEC, onlyFood));
        assertEquals(600, store.getBudget(user, DEC, TODAY).allocated());
    }

    @Test
    void figuresAndLevels() throws Exception {
        FinanceStore finance = new FinanceStore();
        store.saveLimit(user, DEC, 2500);
        store.saveCategoryBudgets(user, DEC, Map.of("Food", 100.0, "School", 100.0, "Shopping", 100.0));
        for (Object[] row : List.of(new Object[]{"Food", 79.9}, new Object[]{"School", 80.0},
                new Object[]{"Shopping", 90.0}, new Object[]{"Others", 0.1})) {
            finance.addExpense(user, new FinanceStore.Expense(null, "2026-12-01", null, (String) row[0], "x",
                    (Double) row[1], false), LocalTime.NOON);
        }
        BudgetStore.BudgetView view = store.getBudget(user, DEC, TODAY);
        assertEquals(250, view.spent());
        assertEquals(10, view.percentUsed());
        assertEquals(18, view.daysRemaining());
        assertFalse(view.overspent());
        assertEquals(List.of("OK", "OK", "WARN", "HIGH", "OK", "OK"),
                view.categories().stream().map(BudgetStore.CategoryStatus::level).toList());
        assertNull(view.categories().get(5).budget());
    }

    @Test
    void newMonthUsesTheDefaultAndCopiesCategories() throws Exception {
        store.saveLimit(user, DEC, 5000);
        store.saveCategoryBudgets(user, DEC, Map.of("Food", 3000.0));
        preferences(8000.0, true);
        BudgetStore.BudgetView view = january();
        assertEquals(8000, view.budget());
        assertEquals(3000, view.allocated());
        assertNull(view.notice());

        store.saveLimit(user, JAN, 9000);
        assertEquals(9000, january().budget(), "preparing again changes nothing");
    }

    @Test
    void copiedCategoriesThatDoNotFitLeaveANotice() throws Exception {
        store.saveLimit(user, DEC, 5000);
        store.saveCategoryBudgets(user, DEC, Map.of("Food", 3000.0));
        preferences(2000.0, true);
        BudgetStore.BudgetView view = january();
        assertEquals(2000, view.budget());
        assertEquals(0, view.allocated());
        assertTrue(view.notice().contains("NT$ 3,000"));
        assertNull(store.saveCategoryBudgets(user, JAN, Map.of("Food", 1000.0)));
        assertNull(january().notice());
    }

    @Test
    void nothingIsCreatedWithoutAutoResetOrADefault() throws Exception {
        preferences(8000.0, false);
        assertEquals(0, january().budget());
        int second = TestDatabase.addUser("c@b.co");
        store.prepareMonth(second, JAN);
        assertEquals(0, store.getBudget(second, JAN, TODAY).budget());
    }

    @Test
    void manyRequestsPrepareTheMonthOnce() throws Exception {
        preferences(8000.0, true);
        IntStream.range(0, 12).parallel().forEach(i -> {
            try {
                store.prepareMonth(user, JAN);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        assertEquals(8000, january().budget());
    }
}
