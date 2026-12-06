import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

public class Main {

    public static void main(String[] args) throws Exception {
        Database.init();
        FinanceStore store = new FinanceStore();
        BudgetCoach coach = new BudgetCoach();
        AuthStore authStore = new AuthStore();

        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public", Location.CLASSPATH);
        }).start(7070);

        app.get("/api/health", ctx -> ctx.json(Map.of("status", "ok")));

        app.post("/api/auth/signup", ctx -> {
            AuthStore.SignupRequest req = ctx.bodyAsClass(AuthStore.SignupRequest.class);
            String error = authStore.validateSignup(req);
            if (error != null) {
                ctx.status(400).json(Map.of("error", error));
                return;
            }
            AuthStore.UserProfile user = authStore.register(req);
            if (user == null) {
                ctx.status(409).json(Map.of("error", "An account with this email already exists."));
                return;
            }
            ctx.status(201).json(Map.of("message", "Account created", "user", user));
        });

        app.post("/api/auth/login", ctx -> {
            AuthStore.LoginRequest req = ctx.bodyAsClass(AuthStore.LoginRequest.class);
            AuthStore.UserProfile user = authStore.authenticate(req);
            if (user == null) {
                ctx.status(401).json(Map.of("error", "Invalid email or password."));
                return;
            }
            ctx.json(Map.of("message", "Signed in", "user", user));
        });

        app.post("/api/expenses", ctx -> {
            FinanceStore.Expense e = ctx.bodyAsClass(FinanceStore.Expense.class);
            String error = store.validateExpense(e);
            if (error != null) {
                ctx.status(400).json(Map.of("error", error));
                return;
            }
            store.addExpense(e);
            ctx.status(201).json(Map.of("message", "Expense added"));
        });

        app.get("/api/expenses", ctx -> {
            String category = ctx.queryParam("category");
            ctx.json(store.listExpenses(category));
        });

        app.get("/api/total", ctx -> {
            ctx.json(Map.of("total", store.getTotalSpent()));
        });

        app.delete("/api/expenses/{id}", ctx -> {
            int id = Integer.parseInt(ctx.pathParam("id"));
            store.deleteExpense(id);
            ctx.json(Map.of("message", "Expense deleted"));
        });

        app.get("/api/budget", ctx -> {
            String month = ctx.queryParam("month");
            if (month == null || month.isBlank()) {
                month = YearMonth.now().toString();
            }
            if (!store.isValidMonth(month)) {
                ctx.status(400).json(Map.of("error", "Invalid month. Use YYYY-MM."));
                return;
            }
            ctx.json(store.getBudgetSummary(month));
        });

        app.put("/api/budget", ctx -> {
            FinanceStore.Budget b = ctx.bodyAsClass(FinanceStore.Budget.class);
            if (b == null || !store.isValidMonth(b.month())) {
                ctx.status(400).json(Map.of("error", "Invalid month. Use YYYY-MM."));
                return;
            }
            if (!Double.isFinite(b.amount()) || b.amount() <= 0) {
                ctx.status(400).json(Map.of("error", "Budget amount must be greater than 0."));
                return;
            }
            ctx.json(store.upsertBudget(b.month(), b.amount()));
        });

        app.get("/api/dashboard", ctx -> {
            String month = ctx.queryParam("month");
            if (month == null || month.isBlank()) {
                month = YearMonth.now().toString();
            }
            if (!store.isValidMonth(month)) {
                ctx.status(400).json(Map.of("error", "Invalid month. Use YYYY-MM."));
                return;
            }

            FinanceStore.BudgetSummary summary = store.getBudgetSummary(month);
            Map<LocalDate, Double> dailyTotals = store.getDailyTotals(month);
            BudgetCoach.CoachResult coachResult = coach.analyze(
                    month,
                    summary.budget(),
                    summary.spent(),
                    dailyTotals,
                    LocalDate.now()
            );

            ctx.json(Map.of(
                    "totalAllTime", store.getTotalSpent(),
                    "budgetSummary", summary,
                    "coach", coachResult,
                    "categoryBreakdown", store.getCategoryBreakdown(month)
            ));
        });
    }
}