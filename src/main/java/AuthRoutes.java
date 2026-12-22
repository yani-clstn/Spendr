import io.javalin.Javalin;
import io.javalin.http.UnauthorizedResponse;
import java.util.Map;

public class AuthRoutes {

    private final AuthStore authStore = new AuthStore();

    public void add(Javalin app) {
        app.post("/api/auth/signup", ctx -> {
            AuthStore.SignupRequest req = Web.readBody(ctx, AuthStore.SignupRequest.class);
            Web.rejectIfInvalid(authStore.validateSignup(req));
            AuthStore.UserProfile user = authStore.register(req, Web.currentUser(ctx));
            if (user == null) {
                ctx.status(409).json(Map.of("error", "An account with this email already exists."));
                return;
            }
            Web.startSession(ctx, user, false);
            ctx.status(201).json(Map.of("message", "Account created", "user", user));
        });

        app.post("/api/auth/login", ctx -> {
            AuthStore.LoginRequest req = Web.readBody(ctx, AuthStore.LoginRequest.class);
            AuthStore.UserProfile user = authStore.authenticate(req);
            if (user == null) {
                throw new UnauthorizedResponse("Invalid email or password.");
            }
            Web.startSession(ctx, user, req.remember());
            ctx.json(Map.of("message", "Signed in", "user", user));
        });

        app.post("/api/auth/guest", ctx -> {
            AuthStore.UserProfile user = Web.currentUser(ctx);
            if (user == null || !user.guest()) {
                user = authStore.createGuest();
                Web.startSession(ctx, user, false);
            }
            ctx.json(Map.of("message", "Guest session ready", "user", user));
        });

        app.post("/api/auth/logout", ctx -> {
            Web.endSession(ctx);
            ctx.json(Map.of("message", "Signed out"));
        });

        app.get("/api/auth/me", ctx -> ctx.json(Web.requireUser(ctx)));
    }
}
