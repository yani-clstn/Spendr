import io.javalin.Javalin;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

public class CoachRoutes {

    private final FinanceStore store = new FinanceStore();
    private final BudgetCoach coach = new BudgetCoach();

    public void add(Javalin app) {
        app.get("/api/dashboard", ctx -> {
            int userId = Web.requireUser(ctx).id();
            YearMonth yearMonth = Web.readMonth(ctx);
            String month = yearMonth.toString();
            LocalDate today = LocalDate.now();
            LocalDate referenceDate = BudgetCoach.referenceDate(yearMonth, today);

            FinanceStore.BudgetSummary summary = store.getBudgetSummary(userId, month);
            BudgetCoach.CoachResult coachResult = coach.analyze(
                    yearMonth,
                    summary.budget(),
                    summary.spent(),
                    store.getMonthSpentThrough(userId, month, referenceDate),
                    store.getLastExpenseDate(userId, referenceDate),
                    today
            );

            ctx.json(Map.of(
                    "totalAllTime", store.getTotalSpent(userId),
                    "budgetSummary", summary,
                    "coach", coachResult,
                    "categoryBreakdown", store.getCategoryBreakdown(userId, month)
            ));
        });
    }
}
