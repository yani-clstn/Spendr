import com.fasterxml.jackson.core.JsonProcessingException;
import io.javalin.Javalin;
import io.javalin.http.HttpResponseException;
import io.javalin.http.staticfiles.Location;
import java.util.Map;

public class Main {

    public static void main(String[] args) throws Exception {
        Database.init();
        createApp().start(7070);
        new RecurringJob().start();
    }

    public static Javalin createApp() {
        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public", Location.CLASSPATH);
        });
        addErrorHandlers(app);

        app.get("/api/health", ctx -> ctx.json(Map.of("status", "ok")));
        new AuthRoutes().add(app);
        new ExpenseRoutes().add(app);
        new BudgetRoutes().add(app);
        new CoachRoutes().add(app);
        new RecurringRoutes().add(app);
        new SettingsRoutes().add(app);
        return app;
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
}
