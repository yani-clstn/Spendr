import com.fasterxml.jackson.core.JsonProcessingException;
import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.HttpResponseException;
import io.javalin.http.SameSite;
import io.javalin.http.UnauthorizedResponse;
import io.javalin.http.staticfiles.Location;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

public class Main {

    private static final String SESSION_COOKIE = "spendr_session";

    private static final FinanceStore store = new FinanceStore();
    private static final BudgetCoach coach = new BudgetCoach();
    private static final AuthStore authStore = new AuthStore();
    private static final SessionStore sessions = new SessionStore();

    public static void main(String[] args) throws Exception {
        Database.init();

        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public", Location.CLASSPATH);
        });

        addErrorHandlers(app);
        addAuthRoutes(app);
        addFinanceRoutes(app);

        app.start(7070);
    }

    /** Every error is sent as {"error": "..."} so the pages can show it. */
    private static void addErrorHandlers(Javalin app) {
        app.exception(HttpResponseException.class, (ex, ctx) ->
                ctx.status(ex.getStatus()).json(Map.of("error", ex.getMessage())));
        app.exception(JsonProcessingException.class, (ex, ctx) ->
                ctx.status(400).json(Map.of("error", "Invalid request body.")));
        app.exception(Exception.class, (ex, ctx) -> {
            ex.printStackTrace();
            ctx.status(500).json(Map.of("error", "Something went wrong on the server."));
        });
    }

    private static void addAuthRoutes(Javalin app) {
        app.get("/api/health", ctx -> ctx.json(Map.of("status", "ok")));

        app.post("/api/auth/signup", ctx -> {
            AuthStore.SignupRequest req = readBody(ctx, AuthStore.SignupRequest.class);
            rejectIfInvalid(authStore.validateSignup(req));
            AuthStore.UserProfile user = authStore.register(req, currentUser(ctx));
            if (user == null) {
                ctx.status(409).json(Map.of("error", "An account with this email already exists."));
                return;
            }
            startSession(ctx, user, false);
            ctx.status(201).json(Map.of("message", "Account created", "user", user));
        });

        app.post("/api/auth/login", ctx -> {
            AuthStore.LoginRequest req = readBody(ctx, AuthStore.LoginRequest.class);
            AuthStore.UserProfile user = authStore.authenticate(req);
            if (user == null) {
                throw new UnauthorizedResponse("Invalid email or password.");
            }
            startSession(ctx, user, req.remember());
            ctx.json(Map.of("message", "Signed in", "user", user));
        });

        app.post("/api/auth/guest", ctx -> {
            AuthStore.UserProfile user = currentUser(ctx);
            if (user == null || !user.guest()) {
                user = authStore.createGuest();
                startSession(ctx, user, false);
            }
            ctx.json(Map.of("message", "Guest session ready", "user", user));
        });

        app.post("/api/auth/logout", ctx -> {
            sessions.delete(ctx.cookie(SESSION_COOKIE));
            ctx.removeCookie(SESSION_COOKIE, "/");
            ctx.json(Map.of("message", "Signed out"));
        });

        app.get("/api/auth/me", ctx -> ctx.json(requireUser(ctx)));
    }

    private static void addFinanceRoutes(Javalin app) {
        app.post("/api/expenses", ctx -> {
            int userId = requireUser(ctx).id();
            FinanceStore.Expense e = readBody(ctx, FinanceStore.Expense.class);
            rejectIfInvalid(store.validateExpense(e));
            store.addExpense(userId, e);
            ctx.status(201).json(Map.of("message", "Expense added"));
        });

        app.get("/api/expenses", ctx -> {
            int userId = requireUser(ctx).id();
            ctx.json(store.listExpenses(userId, ctx.queryParam("category")));
        });

        app.get("/api/total", ctx -> {
            int userId = requireUser(ctx).id();
            ctx.json(Map.of("total", store.getTotalSpent(userId)));
        });

        app.delete("/api/expenses/{id}", ctx -> {
            int userId = requireUser(ctx).id();
            int id;
            try {
                id = Integer.parseInt(ctx.pathParam("id"));
            } catch (NumberFormatException ex) {
                throw new BadRequestResponse("Invalid expense id.");
            }
            if (!store.deleteExpense(userId, id)) {
                ctx.status(404).json(Map.of("error", "Expense not found."));
                return;
            }
            ctx.json(Map.of("message", "Expense deleted"));
        });

        app.get("/api/budget", ctx -> {
            int userId = requireUser(ctx).id();
            ctx.json(store.getBudgetSummary(userId, readMonth(ctx)));
        });

        app.put("/api/budget", ctx -> {
            int userId = requireUser(ctx).id();
            FinanceStore.Budget b = readBody(ctx, FinanceStore.Budget.class);
            if (!store.isValidMonth(b.month())) {
                throw new BadRequestResponse("Invalid month. Use YYYY-MM.");
            }
            rejectIfInvalid(Money.validate("Budget amount", b.amount()));
            ctx.json(store.upsertBudget(userId, b.month(), b.amount()));
        });

        app.get("/api/dashboard", ctx -> {
            int userId = requireUser(ctx).id();
            String month = readMonth(ctx);
            YearMonth yearMonth = YearMonth.parse(month);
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

    private static AuthStore.UserProfile currentUser(Context ctx) throws Exception {
        return sessions.findUser(ctx.cookie(SESSION_COOKIE));
    }

    private static AuthStore.UserProfile requireUser(Context ctx) throws Exception {
        AuthStore.UserProfile user = currentUser(ctx);
        if (user == null) throw new UnauthorizedResponse("Please sign in.");
        return user;
    }

    private static void startSession(Context ctx, AuthStore.UserProfile user, boolean remember) throws Exception {
        sessions.delete(ctx.cookie(SESSION_COOKIE));
        Cookie cookie = new Cookie(SESSION_COOKIE, sessions.create(user.id(), remember));
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setSameSite(SameSite.LAX);
        // -1 means the browser forgets the cookie when it closes
        cookie.setMaxAge(remember ? SessionStore.REMEMBER_SECONDS : -1);
        ctx.cookie(cookie);
    }

    private static <T> T readBody(Context ctx, Class<T> type) {
        // Javalin throws a NullPointerException when the JSON is just null
        if (ctx.body().trim().equals("null")) throw new BadRequestResponse("Invalid request body.");
        return ctx.bodyAsClass(type);
    }

    private static void rejectIfInvalid(String error) {
        if (error != null) throw new BadRequestResponse(error);
    }

    private static String readMonth(Context ctx) {
        String month = ctx.queryParam("month");
        if (month == null || month.isBlank()) return YearMonth.now().toString();
        if (!store.isValidMonth(month)) throw new BadRequestResponse("Invalid month. Use YYYY-MM.");
        return month;
    }
}
