import io.javalin.Javalin;
import io.javalin.http.NotFoundResponse;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public class ExpenseRoutes {

    private final FinanceStore store = new FinanceStore();

    public void add(Javalin app) {
        app.get("/api/expenses", ctx -> {
            int userId = Web.requireUser(ctx).id();
            List<FinanceStore.Expense> items = store.findExpenses(userId, ctx.queryParam("q"),
                    ctx.queryParam("category"), FinanceStore.namedRange(ctx.queryParam("range"), LocalDate.now()));
            ctx.json(Map.of("items", items, "summary", store.summarize(items)));
        });

        app.post("/api/expenses", ctx -> {
            int userId = Web.requireUser(ctx).id();
            FinanceStore.Expense e = Web.readBody(ctx, FinanceStore.Expense.class);
            Web.rejectIfInvalid(store.validateExpense(e));
            store.addExpense(userId, e, LocalTime.now());
            ctx.status(201).json(Map.of("message", "Expense added"));
        });

        app.put("/api/expenses/{id}", ctx -> {
            int userId = Web.requireUser(ctx).id();
            int id = Web.readId(ctx);
            FinanceStore.Expense e = Web.readBody(ctx, FinanceStore.Expense.class);
            Web.rejectIfInvalid(store.validateExpense(e));
            if (!store.updateExpense(userId, id, e)) throw new NotFoundResponse("Expense not found.");
            ctx.json(Map.of("message", "Expense updated"));
        });

        app.delete("/api/expenses/{id}", ctx -> {
            int userId = Web.requireUser(ctx).id();
            if (!store.deleteExpense(userId, Web.readId(ctx))) {
                throw new NotFoundResponse("Expense not found.");
            }
            ctx.json(Map.of("message", "Expense deleted"));
        });
    }
}
