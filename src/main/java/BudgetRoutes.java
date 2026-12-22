import io.javalin.Javalin;

public class BudgetRoutes {

    private final FinanceStore store = new FinanceStore();

    public void add(Javalin app) {
        app.get("/api/budget", ctx -> {
            int userId = Web.requireUser(ctx).id();
            ctx.json(store.getBudgetSummary(userId, Web.readMonth(ctx).toString()));
        });

        app.put("/api/budget", ctx -> {
            int userId = Web.requireUser(ctx).id();
            FinanceStore.Budget b = Web.readBody(ctx, FinanceStore.Budget.class);
            String month = Web.parseMonth(b.month()).toString();
            Web.rejectIfInvalid(Money.validate("Budget amount", b.amount()));
            ctx.json(store.upsertBudget(userId, month, b.amount()));
        });
    }
}
