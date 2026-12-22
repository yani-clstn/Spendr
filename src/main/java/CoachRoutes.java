import io.javalin.Javalin;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Overview, Smart Coach and the monthly report. All use the same calculations, so their figures always match. */
public class CoachRoutes {

    private final FinanceStore finance = new FinanceStore();
    private final BudgetStore budgets = new BudgetStore();
    private final SettingsStore settings = new SettingsStore();
    private final RecurringStore recurring = new RecurringStore();
    private final BudgetCoach coach = new BudgetCoach();
    private final SpendingStats stats = new SpendingStats();
    private final InsightWriter insights = new InsightWriter();

    public void add(Javalin app) {
        app.get("/api/overview", ctx -> {
            int userId = Web.requireUser(ctx).id();
            YearMonth month = Web.readMonth(ctx);
            LocalDate today = LocalDate.now();
            Map<String, Object> result = calculate(userId, month, today);
            LocalDate reference = BudgetCoach.referenceDate(month, today);
            // The week may include later-dated expenses
            Map<LocalDate, Double> daily = finance.getDailyTotals(userId, FinanceStore.weekOf(reference).to());
            result.put("week", stats.week(daily, reference));
            result.put("alerts", alerts(userId, month, today, result));
            ctx.json(result);
        });

        app.get("/api/report", ctx -> {
            AuthStore.UserProfile user = Web.requireUser(ctx);
            YearMonth month = Web.readMonth(ctx);
            Map<String, Object> result = calculate(user.id(), month, LocalDate.now());
            result.put("name", user.name());
            result.put("expenses", finance.findExpenses(user.id(), null, null,
                    new FinanceStore.DateRange(month.atDay(1), month.atEndOfMonth())));
            ctx.json(result);
        });

        app.get("/api/coach", ctx -> {
            int userId = Web.requireUser(ctx).id();
            YearMonth month = Web.readMonth(ctx);
            LocalDate today = LocalDate.now();
            Map<String, Object> result = calculate(userId, month, today);
            LocalDate reference = BudgetCoach.referenceDate(month, today);
            Map<LocalDate, Double> daily = finance.getDailyTotals(userId, reference);
            result.put("velocity", stats.velocity(daily, reference));
            result.put("peak", stats.weekdayPeak(daily, reference));
            result.put("tips", insights.tips((BudgetStore.BudgetView) result.get("budget")));
            ctx.json(result);
        });
    }

    private Map<String, Object> calculate(int userId, YearMonth month, LocalDate today) throws SQLException {
        budgets.prepareMonth(userId, YearMonth.from(today));
        BudgetStore.BudgetView budget = budgets.getBudget(userId, month, today);
        LocalDate reference = BudgetCoach.referenceDate(month, today);

        Map<String, Object> result = new HashMap<>();
        result.put("budget", budget);
        double upcomingBills = month.equals(YearMonth.from(today))
                ? recurring.overview(userId, today).summary().upcoming() : 0;
        result.put("coach", coach.analyze(month, budget.budget(), budget.spent(),
                finance.getMonthSpentThrough(userId, month, reference),
                finance.getRecurringSpentThrough(userId, month, reference), upcomingBills, today));
        result.put("streak", stats.streak(finance.getDailyTotals(userId, reference), reference));
        return result;
    }

    private List<InsightWriter.Alert> alerts(int userId, YearMonth month, LocalDate today,
                                             Map<String, Object> result) throws SQLException {
        SettingsStore.Alerts rules = settings.getAlerts(userId);
        BudgetStore.BudgetView budget = (BudgetStore.BudgetView) result.get("budget");
        List<InsightWriter.Alert> alerts = new ArrayList<>();
        if (rules.overspend()) {
            alerts.addAll(insights.budgetAlerts(budget, settings.getPreferences(userId).alertThreshold()));
        }
        if (!month.equals(YearMonth.from(today))) return alerts;

        double safeToSpend = ((BudgetCoach.CoachResult) result.get("coach")).safeToSpendDaily();
        if (rules.daily() && safeToSpend > 0) {
            alerts.add(insights.dailyReminder(safeToSpend));
        }
        InsightWriter.Alert streak = insights.streakAlert(((SpendingStats.Streak) result.get("streak")).current());
        if (rules.streak() && streak != null) {
            alerts.add(streak);
        }
        if (rules.autoLog()) {
            for (RecurringStore.Item item : recurring.autoLogOn(userId, today.plusDays(1), today)) {
                alerts.add(insights.autoLogReminder(item.name(), item.amount()));
            }
        }
        return alerts;
    }
}
