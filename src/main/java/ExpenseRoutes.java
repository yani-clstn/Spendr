import io.javalin.Javalin;
import java.util.Map;

public class ExpenseRoutes {

    private final FinanceStore store = new FinanceStore();

    public void add(Javalin app) {
        app.post("/api/expenses", ctx -> {
            int userId = Web.requireUser(ctx).id();
            FinanceStore.Expense e = Web.readBody(ctx, FinanceStore.Expense.class);
            Web.rejectIfInvalid(store.validateExpense(e));
            store.addExpense(userId, e);
            ctx.status(201).json(Map.of("message", "Expense added"));
        });

        app.get("/api/expenses", ctx -> {
            int userId = Web.requireUser(ctx).id();
            ctx.json(store.listExpenses(userId, ctx.queryParam("category")));
        });

        app.get("/api/total", ctx -> {
            int userId = Web.requireUser(ctx).id();
            ctx.json(Map.of("total", store.getTotalSpent(userId)));
        });

        app.delete("/api/expenses/{id}", ctx -> {
            int userId = Web.requireUser(ctx).id();
            if (!store.deleteExpense(userId, Web.readId(ctx))) {
                ctx.status(404).json(Map.of("error", "Expense not found."));
                return;
            }
            ctx.json(Map.of("message", "Expense deleted"));
        });
    }
}
