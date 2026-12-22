import io.javalin.Javalin;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

public class BudgetRoutes {

    public record LimitRequest(String month, double amount) {}
    public record CategoriesRequest(String month, Map<String, Double> amounts) {}

    private final BudgetStore store = new BudgetStore();

    public void add(Javalin app) {
        app.get("/api/budget", ctx -> {
            int userId = Web.requireUser(ctx).id();
            store.prepareMonth(userId, YearMonth.now());
            ctx.json(store.getBudget(userId, Web.readMonth(ctx), LocalDate.now()));
        });

        app.put("/api/budget", ctx -> {
            int userId = Web.requireUser(ctx).id();
            LimitRequest req = Web.readBody(ctx, LimitRequest.class);
            YearMonth month = Web.parseMonth(req.month());
            Web.rejectIfInvalid(store.saveLimit(userId, month, req.amount()));
            ctx.json(store.getBudget(userId, month, LocalDate.now()));
        });

        app.put("/api/budget/categories", ctx -> {
            int userId = Web.requireUser(ctx).id();
            CategoriesRequest req = Web.readBody(ctx, CategoriesRequest.class);
            YearMonth month = Web.parseMonth(req.month());
            Web.rejectIfInvalid(store.saveCategoryBudgets(userId, month, req.amounts()));
            ctx.json(store.getBudget(userId, month, LocalDate.now()));
        });
    }
}
