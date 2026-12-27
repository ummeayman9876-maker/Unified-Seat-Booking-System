package com.usbs.service;

import com.usbs.db.Database;
import com.usbs.model.User;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/** Registration and login. Passwords are stored only as salted PBKDF2 hashes. */
public class AuthService {

    private static final int ITERATIONS = 600_000;
    private final Database db;
    private final SecureRandom random = new SecureRandom();

    public AuthService(Database db) { this.db = db; }

    public User register(String username, String password, String fullName, User.Role role) {
        String name = username == null ? "" : username.trim().toLowerCase();
        if (!name.matches("[a-z0-9_]{3,30}"))
            throw new BookingException("Username must be 3-30 letters, digits or underscores.");
        if (password == null || password.length() < 8)
            throw new BookingException("Password must be at least 8 characters.");
        if (fullName == null || fullName.isBlank() || fullName.trim().length() > 80)
            throw new BookingException("Enter your full name (up to 80 characters).");

        byte[] salt = new byte[16];
        random.nextBytes(salt);
        String hash = hash(password, salt);

        return db.transaction(c -> {
            if (!Database.query(c, "SELECT 1 FROM users WHERE username=?", r -> 1, name).isEmpty())
                throw new BookingException("That username is already taken.");
            long id = Database.insert(c,
                    "INSERT INTO users(username,password_hash,salt,full_name,role) VALUES(?,?,?,?,?)",
                    name, hash, HexFormat.of().formatHex(salt), fullName.trim(), role);
            return new User(id, name, fullName.trim(), role);
        });
    }

    public User login(String username, String password) {
        String name = username == null ? "" : username.trim().toLowerCase();
        record Row(User user, String hash, String salt) { }
        var rows = db.read(c -> Database.query(c, "SELECT * FROM users WHERE username=?",
                r -> new Row(new User(r.getLong("id"), r.getString("username"), r.getString("full_name"),
                        User.Role.valueOf(r.getString("role"))),
                        r.getString("password_hash"), r.getString("salt")), name));
        if (!rows.isEmpty()) {
            Row row = rows.get(0);
            String candidate = hash(password == null ? "" : password, HexFormat.of().parseHex(row.salt()));
            if (MessageDigest.isEqual(candidate.getBytes(), row.hash().getBytes())) return row.user();
        }
        throw new BookingException("Incorrect username or password.");
    }

    private static String hash(String password, byte[] salt) {
        try {
            var spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
            var factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return HexFormat.of().formatHex(factory.generateSecret(spec).getEncoded());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
