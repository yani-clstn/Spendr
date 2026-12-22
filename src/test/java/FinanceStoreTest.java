import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FinanceStoreTest {

    private final FinanceStore store = new FinanceStore();
    private int user;
    private int other;

    private FinanceStore.Expense expense(String date, String category, String description, double amount) {
        return new FinanceStore.Expense(null, date, null, category, description, amount, false);
    }

    private void add(String date, String category, String description, double amount) throws Exception {
        store.addExpense(user, expense(date, category, description, amount), LocalTime.of(9, 5));
    }

    @BeforeEach
    void setUp() throws Exception {
        TestDatabase.create();
        user = TestDatabase.addUser("a@b.co");
        other = TestDatabase.addUser("b@b.co");
    }

    @Test
    void validation() {
        assertNull(store.validateExpense(expense("2026-12-01", "Food", "Lunch", 1)));
        assertNotNull(store.validateExpense(expense("2026-02-30", "Food", "Lunch", 1)));
        assertNotNull(store.validateExpense(expense(null, "Food", "Lunch", 1)));
        assertNotNull(store.validateExpense(expense("2026-12-01", "Banana", "Lunch", 1)));
        assertNotNull(store.validateExpense(expense("2026-12-01", "Food", " ", 1)));
        assertNotNull(store.validateExpense(expense("2026-12-01", "Food", "Lunch", 0)));
        assertNotNull(store.validateExpense(expense("2026-12-01", "Food", "Lunch", Double.NaN)));
    }

    @Test
    void editingKeepsTheTimeAndOnlyWorksForTheOwner() throws Exception {
        add("2026-12-01", "Food", "Lunch", 100);
        int id = store.findExpenses(user, null, null, null).get(0).id();
        FinanceStore.Expense changed = expense("2026-12-02", "School", "Books", 250);
        assertFalse(store.updateExpense(other, id, changed));
        assertFalse(store.deleteExpense(other, id));
        assertTrue(store.updateExpense(user, id, changed));
        FinanceStore.Expense saved = store.findExpenses(user, null, null, null).get(0);
        assertEquals("09:05", saved.expenseTime());
        assertEquals("Books", saved.description());
        assertEquals(0, store.findExpenses(other, null, null, null).size());
    }

    @Test
    void filtersCombineAndSummaryCoversOnlyMatches() throws Exception {
        add("2026-12-20", "Food", "Milk tea", 60);
        add("2026-12-26", "Food", "Hot pot", 340);
        add("2026-12-21", "School", "Milk carton craft", 100);
        add("2026-11-30", "Food", "milk", 50);
        LocalDate today = LocalDate.of(2026, 12, 22);

        List<FinanceStore.Expense> milk = store.findExpenses(user, "MILK", "Food", null);
        assertEquals(List.of("Milk tea", "milk"), milk.stream().map(FinanceStore.Expense::description).toList());
        assertEquals(3, store.findExpenses(user, "", "", FinanceStore.namedRange("week", today)).size());
        assertEquals(1, store.findExpenses(user, null, null, FinanceStore.namedRange("lastMonth", today)).size());
        assertEquals(0, store.findExpenses(user, "100%", null, null).size());

        FinanceStore.ExpenseSummary all = store.summarize(store.findExpenses(user, null, null, null));
        assertEquals(new FinanceStore.ExpenseSummary(550, 4, "Food", 81.8), all);
        assertEquals(new FinanceStore.ExpenseSummary(0, 0, null, 0), store.summarize(List.of()));
    }
}
