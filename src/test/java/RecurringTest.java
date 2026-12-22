import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecurringTest {

    private final RecurringStore store = new RecurringStore();
    private final FinanceStore finance = new FinanceStore();
    private int user;

    @BeforeEach
    void setUp() throws Exception {
        TestDatabase.create();
        user = TestDatabase.addUser("a@b.co");
    }

    private RecurringStore.ItemRequest item(String frequency, int day, Integer month, boolean autoLog) {
        return new RecurringStore.ItemRequest("Rent", "Others", 100, frequency, day, month, autoLog);
    }

    private List<String> dates() throws Exception {
        return finance.findExpenses(user, null, null, null).stream().map(FinanceStore.Expense::expenseDate).toList();
    }

    private RecurringStore.Item only(LocalDate today) throws Exception {
        return store.overview(user, today).items().get(0);
    }

    private static List<LocalDate> due(String frequency, int day, Integer month, String from, String to) {
        return DueDates.between(new DueDates.Schedule(frequency, day, month), LocalDate.parse(from), LocalDate.parse(to));
    }

    @Test
    void shortMonthsUseTheLastDay() {
        assertEquals(List.of(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31),
                LocalDate.of(2027, 4, 30)), due("MONTHLY", 31, null, "2027-01-01", "2027-04-30"));
        assertEquals(List.of(LocalDate.of(2028, 2, 29)), due("MONTHLY", 31, null, "2028-02-01", "2028-02-29"));
        assertEquals(List.of(LocalDate.of(2027, 2, 28), LocalDate.of(2028, 2, 29)),
                due("YEARLY", 29, 2, "2027-01-01", "2028-12-31"));
        assertEquals(5, due("WEEKLY", 2, null, "2026-12-01", "2026-12-31").size());
    }

    @Test
    void validation() {
        assertNull(store.validate(item("MONTHLY", 31, null, true)));
        assertNull(store.validate(item("YEARLY", 29, 2, true)));
        assertNotNull(store.validate(item("YEARLY", 31, 4, true)));
        assertNotNull(store.validate(item("YEARLY", 1, null, true)));
        assertNotNull(store.validate(item("WEEKLY", 8, null, true)));
        assertNotNull(store.validate(item("DAILY", 1, null, true)));
        assertNotNull(store.validate(item(null, 1, null, true)));
    }

    @Test
    void catchesUpOnceAndNeverRepeats() throws Exception {
        store.add(user, item("MONTHLY", 5, null, true), LocalDate.of(2026, 10, 10));
        assertEquals(0, store.logDue(LocalDate.of(2026, 10, 10)), "October 5 was before the item existed");
        assertEquals(2, store.logDue(LocalDate.of(2026, 12, 20)));
        assertEquals(List.of("2026-12-05", "2026-11-05"), dates());
        assertEquals(0, store.logDue(LocalDate.of(2026, 12, 20)));

        finance.deleteExpense(user, finance.findExpenses(user, null, null, null).get(0).id());
        assertEquals(0, store.logDue(LocalDate.of(2026, 12, 21)), "a deleted expense stays deleted");
        assertEquals("LOGGED", only(LocalDate.of(2026, 12, 21)).status());
    }

    @Test
    void turningAutoLogOnStartsToday() throws Exception {
        store.add(user, item("MONTHLY", 5, null, false), LocalDate.of(2026, 10, 1));
        assertEquals(0, store.logDue(LocalDate.of(2026, 12, 20)));
        int id = only(LocalDate.of(2026, 12, 20)).id();
        assertTrue(store.update(user, id, item("MONTHLY", 5, null, true), LocalDate.of(2026, 12, 20)));
        assertEquals(1, store.logDue(LocalDate.of(2027, 1, 6)));
        assertEquals(List.of("2027-01-05"), dates());
    }

    @Test
    void logNowAndSummary() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 1);
        store.add(user, item("WEEKLY", 2, null, false), today);
        assertEquals(new RecurringStore.Summary(500, 1, 0, 0, 500, 5), store.overview(user, today).summary());
        int id = only(today).id();
        assertNull(store.logNow(user, id, today));
        assertEquals(new RecurringStore.Summary(500, 1, 100, 1, 400, 4), store.overview(user, today).summary());
        assertEquals("UPCOMING", only(today).status());
        assertEquals("2026-12-08", only(today).nextDue());
        for (int i = 0; i < 4; i++) assertNull(store.logNow(user, id, today));
        assertNotNull(store.logNow(user, id, today));
        assertEquals("LOGGED", only(today).status());
        assertEquals("2027-01-05", only(today).nextDue());
    }

    @Test
    void ownersOnlyAndDeletingKeepsExpenses() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 5);
        int other = TestDatabase.addUser("b@b.co");
        store.add(user, item("MONTHLY", 5, null, true), today);
        store.logDue(today);
        int id = only(today).id();
        assertFalse(store.update(other, id, item("MONTHLY", 1, null, true), today));
        assertNotNull(store.logNow(other, id, today));
        assertFalse(store.delete(other, id));
        assertTrue(store.delete(user, id));
        assertEquals(1, dates().size());
        assertEquals(100, finance.getRecurringSpentThrough(user, YearMonth.from(today), today));
        assertEquals(0, store.overview(user, today).items().size());
    }

    @Test
    void remindsTheDayBefore() throws Exception {
        store.add(user, item("MONTHLY", 6, null, true), LocalDate.of(2026, 12, 1));
        LocalDate today = LocalDate.of(2026, 12, 5);
        assertEquals(1, store.autoLogOn(user, today.plusDays(1), today).size());
        assertEquals(0, store.autoLogOn(user, today, today).size());
    }
}
