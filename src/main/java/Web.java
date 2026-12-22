import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.SameSite;
import io.javalin.http.UnauthorizedResponse;
import java.time.YearMonth;

/** Helpers shared by all routes: the session cookie and reading input. */
public class Web {

    private static final String SESSION_COOKIE = "spendr_session";
    private static final SessionStore sessions = new SessionStore();

    public static AuthStore.UserProfile currentUser(Context ctx) throws Exception {
        return sessions.findUser(sessionToken(ctx));
    }

    public static AuthStore.UserProfile requireUser(Context ctx) throws Exception {
        AuthStore.UserProfile user = currentUser(ctx);
        if (user == null) throw new UnauthorizedResponse("Please sign in.");
        return user;
    }

    public static String sessionToken(Context ctx) {
        return ctx.cookie(SESSION_COOKIE);
    }

    public static void startSession(Context ctx, AuthStore.UserProfile user, boolean remember) throws Exception {
        sessions.delete(sessionToken(ctx));
        Cookie cookie = new Cookie(SESSION_COOKIE, sessions.create(user.id(), remember));
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setSameSite(SameSite.LAX);
        // -1 means the browser forgets the cookie when it closes
        cookie.setMaxAge(remember ? SessionStore.REMEMBER_SECONDS : -1);
        ctx.cookie(cookie);
    }

    public static void endSession(Context ctx) throws Exception {
        sessions.delete(sessionToken(ctx));
        ctx.removeCookie(SESSION_COOKIE, "/");
    }

    public static <T> T readBody(Context ctx, Class<T> type) {
        // Javalin throws a NullPointerException when the JSON is just null
        if (ctx.body().trim().equals("null")) throw new BadRequestResponse("Invalid request body.");
        return ctx.bodyAsClass(type);
    }

    public static void rejectIfInvalid(String error) {
        if (error != null) throw new BadRequestResponse(error);
    }

    public static YearMonth readMonth(Context ctx) {
        String month = ctx.queryParam("month");
        return month == null || month.isBlank() ? YearMonth.now() : parseMonth(month);
    }

    public static YearMonth parseMonth(String month) {
        try {
            if (month != null && month.matches("\\d{4}-\\d{2}")) return YearMonth.parse(month);
        } catch (Exception ex) {
            // Falls through to the same message
        }
        throw new BadRequestResponse("Invalid month. Use YYYY-MM.");
    }

    public static int readId(Context ctx) {
        try {
            return Integer.parseInt(ctx.pathParam("id"));
        } catch (NumberFormatException ex) {
            throw new BadRequestResponse("Invalid id.");
        }
    }
}
