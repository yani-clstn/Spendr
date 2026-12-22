import io.javalin.Javalin;
import io.javalin.http.NotFoundResponse;
import java.time.LocalDate;
import java.util.Map;

public class RecurringRoutes {

    private final RecurringStore store = new RecurringStore();

    public void add(Javalin app) {
        app.get("/api/recurring", ctx -> {
            int userId = Web.requireUser(ctx).id();
            ctx.json(store.overview(userId, LocalDate.now()));
        });

        app.post("/api/recurring", ctx -> {
            int userId = Web.requireUser(ctx).id();
            RecurringStore.ItemRequest req = Web.readBody(ctx, RecurringStore.ItemRequest.class);
            Web.rejectIfInvalid(store.validate(req));
            store.add(userId, req, LocalDate.now());
            store.logDue(LocalDate.now()); // it may be due today
            ctx.status(201).json(Map.of("message", "Recurring expense added"));
        });

        app.put("/api/recurring/{id}", ctx -> {
            int userId = Web.requireUser(ctx).id();
            RecurringStore.ItemRequest req = Web.readBody(ctx, RecurringStore.ItemRequest.class);
            Web.rejectIfInvalid(store.validate(req));
            if (!store.update(userId, Web.readId(ctx), req, LocalDate.now())) {
                throw new NotFoundResponse("Recurring item not found.");
            }
            store.logDue(LocalDate.now());
            ctx.json(Map.of("message", "Recurring expense updated"));
        });

        app.delete("/api/recurring/{id}", ctx -> {
            int userId = Web.requireUser(ctx).id();
            if (!store.delete(userId, Web.readId(ctx))) throw new NotFoundResponse("Recurring item not found.");
            ctx.json(Map.of("message", "Recurring expense deleted"));
        });

        app.post("/api/recurring/{id}/log", ctx -> {
            int userId = Web.requireUser(ctx).id();
            Web.rejectIfInvalid(store.logNow(userId, Web.readId(ctx), LocalDate.now()));
            ctx.json(Map.of("message", "Expense logged"));
        });
    }
}
