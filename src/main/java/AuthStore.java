import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class AuthStore {

    public record SignupRequest(String name, String email, String password) {}
    public record LoginRequest(String email, String password) {}
    public record UserProfile(int id, String name, String email) {}

    public String validateSignup(SignupRequest req) {
        if (req == null) return "Invalid request body.";
        if (req.name() == null || req.name().trim().isEmpty()) return "Name is required.";
        if (req.email() == null || !req.email().trim().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return "Please enter a valid email address.";
        }
        if (req.password() == null || req.password().length() < 6) {
            return "Password must be at least 6 characters.";
        }
        return null;
    }

    public UserProfile register(SignupRequest req) throws Exception {
        String cleanName = req.name().trim();
        String cleanEmail = req.email().trim().toLowerCase();

        if (emailExists(cleanEmail)) {
            return null;
        }

        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String salt = Base64.getEncoder().encodeToString(saltBytes);
        String hash = hashPassword(req.password(), saltBytes);

        String sql = "INSERT INTO users (name, email, password_hash, salt, created_at) VALUES (?, ?, ?, ?, ?)";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanName);
            ps.setString(2, cleanEmail);
            ps.setString(3, hash);
            ps.setString(4, salt);
            ps.setString(5, Instant.now().toString());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                int id = keys.next() ? keys.getInt(1) : 0;
                return new UserProfile(id, cleanName, cleanEmail);
            }
        }
    }

    public UserProfile authenticate(LoginRequest req) throws Exception {
        if (req == null || req.email() == null || req.password() == null) {
            return null;
        }
        String cleanEmail = req.email().trim().toLowerCase();
        String sql = "SELECT id, name, email, password_hash, salt FROM users WHERE email = ?";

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
                return new UserProfile(id, name, email);
            }
        }
    }

    private boolean emailExists(String email) throws SQLException {
        String sql = "SELECT 1 FROM users WHERE email = ?";
        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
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