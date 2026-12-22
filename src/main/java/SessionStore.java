import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.Base64;

/** Remembers who is signed in. The browser keeps a random token; the database keeps only its hash. */
public class SessionStore {

    public static final int REMEMBER_SECONDS = 30 * 24 * 60 * 60;
    private static final int DEFAULT_SECONDS = 24 * 60 * 60;

    public String create(int userId, boolean remember) throws Exception {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        long now = Instant.now().getEpochSecond();

        try (Connection con = Database.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM sessions WHERE expires_at <= ?")) {
                ps.setLong(1, now);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (?, ?, ?)")) {
                ps.setString(1, hash(token));
                ps.setInt(2, userId);
                ps.setLong(3, now + (remember ? REMEMBER_SECONDS : DEFAULT_SECONDS));
                ps.executeUpdate();
            }
        }
        return token;
    }

    /** Returns the signed-in user, or null if the token is missing, unknown, or expired. */
    public AuthStore.UserProfile findUser(String token) throws Exception {
        if (token == null || token.isBlank()) return null;
        String sql = "SELECT u.id, u.name, u.email, u.is_guest FROM sessions s "
                + "JOIN users u ON u.id = s.user_id WHERE s.token_hash = ? AND s.expires_at > ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, hash(token));
            ps.setLong(2, Instant.now().getEpochSecond());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                boolean guest = rs.getInt("is_guest") == 1;
                return new AuthStore.UserProfile(
                        rs.getInt("id"), rs.getString("name"), guest ? "" : rs.getString("email"), guest);
            }
        }
    }

    public void delete(String token) throws Exception {
        if (token == null) return;
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM sessions WHERE token_hash = ?")) {
            ps.setString(1, hash(token));
            ps.executeUpdate();
        }
    }

    /** Signs out every other device. */
    public void deleteOthers(int userId, String token) throws Exception {
        Database.update("DELETE FROM sessions WHERE user_id = ? AND token_hash <> ?", userId, hash(token));
    }

    private String hash(String token) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(digest);
    }
}
