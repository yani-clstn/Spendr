import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

public class AuthStore {

    public record SignupRequest(String name, String email, String password) {}
    public record LoginRequest(String email, String password, boolean remember) {}
    public record UserProfile(int id, String name, String email, boolean guest) {}

    public String validateSignup(SignupRequest req) {
        if (req == null) return "Invalid request body.";
        String error = validateNameAndEmail(req.name(), req.email());
        return error != null ? error : validatePassword(req.password());
    }

    public static String validateNameAndEmail(String name, String email) {
        if (name == null || name.isBlank()) return "Name is required.";
        if (email == null || !email.trim().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return "Please enter a valid email address.";
        }
        return null;
    }

    private static String validatePassword(String password) {
        return password == null || password.length() < 6 ? "Password must be at least 6 characters." : null;
    }

    public static String cleanEmail(String email) {
        return email.trim().toLowerCase();
    }

    /** Returns an error message, or null when the password was changed. */
    public String changePassword(UserProfile user, String currentPassword, String newPassword) throws Exception {
        if (authenticate(new LoginRequest(user.email(), currentPassword, false)) == null) {
            return "The current password is not correct.";
        }
        String error = validatePassword(newPassword);
        if (error != null) return error;
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        Database.update("UPDATE users SET password_hash = ?, salt = ? WHERE id = ?",
                hashPassword(newPassword, salt), Base64.getEncoder().encodeToString(salt), user.id());
        return null;
    }

    /**
     * Creates an account, or returns null if the email is already used.
     * When a guest signs up, their guest user becomes the account, so their records are kept.
     */
    public UserProfile register(SignupRequest req, UserProfile currentUser) throws Exception {
        String cleanName = req.name().trim();
        String cleanEmail = cleanEmail(req.email());

        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String salt = Base64.getEncoder().encodeToString(saltBytes);
        String hash = hashPassword(req.password(), saltBytes);

        try (Connection con = Database.getConnection()) {
            con.setAutoCommit(false);
            try {
                int id;
                if (currentUser != null && currentUser.guest()) {
                    id = currentUser.id();
                    upgradeGuest(con, id, cleanName, cleanEmail, hash, salt);
                } else {
                    id = insertUser(con, cleanName, cleanEmail, hash, salt, false);
                }
                Database.claimOldRecords(con, id);
                con.commit();
                return new UserProfile(id, cleanName, cleanEmail, false);
            } catch (SQLiteException ex) {
                con.rollback();
                if (ex.getResultCode() == SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE) return null;
                throw ex;
            }
        }
    }

    public UserProfile createGuest() throws SQLException {
        String name = "Guest Student";
        // Guests have no password, and authenticate() never accepts a guest
        String placeholderEmail = "guest-" + UUID.randomUUID();
        try (Connection con = Database.getConnection()) {
            int id = insertUser(con, name, placeholderEmail, "", "", true);
            return new UserProfile(id, name, "", true);
        }
    }

    private int insertUser(Connection con, String name, String email, String hash, String salt,
                           boolean guest) throws SQLException {
        String sql = "INSERT INTO users (name, email, password_hash, salt, created_at, is_guest) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, hash);
            ps.setString(4, salt);
            ps.setString(5, Instant.now().toString());
            ps.setInt(6, guest ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("The new user has no id.");
                return keys.getInt(1);
            }
        }
    }

    private void upgradeGuest(Connection con, int id, String name, String email, String hash,
                              String salt) throws SQLException {
        String sql = "UPDATE users SET name = ?, email = ?, password_hash = ?, salt = ?, is_guest = 0 "
                + "WHERE id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, hash);
            ps.setString(4, salt);
            ps.setInt(5, id);
            ps.executeUpdate();
        }
    }

    public UserProfile authenticate(LoginRequest req) throws Exception {
        if (req == null || req.email() == null || req.password() == null) {
            return null;
        }
        String cleanEmail = cleanEmail(req.email());
        String sql = "SELECT id, name, email, password_hash, salt FROM users WHERE email = ? AND is_guest = 0";

        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, cleanEmail);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                int id = rs.getInt("id");
                String name = rs.getString("name");
                String email = rs.getString("email");
                String storedHash = rs.getString("password_hash");
                byte[] saltBytes = Base64.getDecoder().decode(rs.getString("salt"));

                String candidateHash = hashPassword(req.password(), saltBytes);
                if (!MessageDigest.isEqual(storedHash.getBytes(), candidateHash.getBytes())) {
                    return null;
                }
                return new UserProfile(id, name, email, false);
            }
        }
    }

    private String hashPassword(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 65536, 256);
        SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] hash = skf.generateSecret(spec).getEncoded();
        return Base64.getEncoder().encodeToString(hash);
    }
}
