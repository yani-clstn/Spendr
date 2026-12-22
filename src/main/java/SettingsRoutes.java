import io.javalin.Javalin;

public class SettingsRoutes {

    private final SettingsStore store = new SettingsStore();

    public void add(Javalin app) {
        app.get("/api/rates", ctx -> ctx.json(store.getRates(Web.requireUser(ctx).id())));
    }
}
