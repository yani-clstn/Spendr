import io.javalin.Javalin;
import io.javalin.http.ForbiddenResponse;
import java.time.YearMonth;
import java.util.Map;

public class SettingsRoutes {

    public record PasswordRequest(String currentPassword, String newPassword) {}
    public record DeleteRequest(String confirm) {}

    private final SettingsStore store = new SettingsStore();
    private final AuthStore authStore = new AuthStore();
    private final SessionStore sessions = new SessionStore();

    public void add(Javalin app) {
        app.get("/api/rates", ctx -> ctx.json(store.getRates(Web.requireUser(ctx).id())));

        app.get("/api/settings/profile", ctx -> ctx.json(store.getProfile(requireAccount(Web.requireUser(ctx)).id())));

        app.put("/api/settings/profile", ctx -> {
            int userId = requireAccount(Web.requireUser(ctx)).id();
            Web.rejectIfInvalid(store.saveProfile(userId, Web.readBody(ctx, SettingsStore.Profile.class)));
            ctx.json(store.getProfile(userId));
        });

        app.put("/api/settings/password", ctx -> {
            AuthStore.UserProfile user = requireAccount(Web.requireUser(ctx));
            PasswordRequest req = Web.readBody(ctx, PasswordRequest.class);
            Web.rejectIfInvalid(authStore.changePassword(user, req.currentPassword(), req.newPassword()));
            sessions.deleteOthers(user.id(), Web.sessionToken(ctx));
            ctx.json(Map.of("message", "Password changed"));
        });

        app.get("/api/settings/preferences", ctx -> ctx.json(store.getPreferences(Web.requireUser(ctx).id())));

        app.put("/api/settings/preferences", ctx -> {
            int userId = Web.requireUser(ctx).id();
            Web.rejectIfInvalid(store.savePreferences(userId, Web.readBody(ctx, SettingsStore.Preferences.class)));
            ctx.json(store.getPreferences(userId));
        });

        app.get("/api/settings/alerts", ctx -> ctx.json(store.getAlerts(Web.requireUser(ctx).id())));

        app.put("/api/settings/alerts", ctx -> {
            int userId = Web.requireUser(ctx).id();
            store.saveAlerts(userId, Web.readBody(ctx, SettingsStore.Alerts.class));
            ctx.json(store.getAlerts(userId));
        });

        app.delete("/api/settings/records", ctx -> {
            int userId = Web.requireUser(ctx).id();
            if (!"DELETE".equals(Web.readBody(ctx, DeleteRequest.class).confirm())) {
                Web.rejectIfInvalid("Type DELETE to confirm.");
            }
            store.deleteRecords(userId, YearMonth.now());
            ctx.json(Map.of("message", "All records deleted"));
        });
    }

    private AuthStore.UserProfile requireAccount(AuthStore.UserProfile user) {
        if (user.guest()) throw new ForbiddenResponse("Save as an account first.");
        return user;
    }
}
