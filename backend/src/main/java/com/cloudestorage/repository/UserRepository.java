package com.cloudestorage.repository;

import com.cloudestorage.model.User;

import java.sql.ResultSet;
import java.sql.SQLException;

// acces la DB pentru User — fără logică de business (hashing/validări sunt în AuthService)
public class UserRepository {

    private static final String COLS = "id, username, password_hash, two_factor_secret, two_factor_enabled, created_at";

    private static User map(ResultSet rs) throws SQLException {
        return new User(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("two_factor_secret"),
                rs.getInt("two_factor_enabled") == 1,
                Db.dt(rs, "created_at")
        );
    }

    public User save(User user) {
        long id = Db.insert(
                "INSERT INTO users (username, password_hash, two_factor_secret, two_factor_enabled, created_at) VALUES (?, ?, ?, ?, ?)",
                user.getUsername(), user.getPasswordHash(), user.getTwoFactorSecret(),
                user.isTwoFactorEnabled(), user.getCreatedAt());
        return new User(id, user.getUsername(), user.getPasswordHash(), user.getTwoFactorSecret(),
                user.isTwoFactorEnabled(), user.getCreatedAt());
    }

    // actualizează parola (hash)
    public User update(User user) {
        int rows = Db.update("UPDATE users SET password_hash = ? WHERE id = ?", user.getPasswordHash(), user.getId());
        if (rows == 0) {
            throw new RuntimeException("Actualizare eșuată: niciun user cu id-ul " + user.getId() + " nu există în baza de date");
        }
        return user;
    }

    public void updateTwoFactor(long userId, String encryptedSecret, boolean enabled) {
        Db.update("UPDATE users SET two_factor_secret = ?, two_factor_enabled = ? WHERE id = ?",
                encryptedSecret, enabled, userId);
    }

    public User findByUsername(String username) {
        return Db.queryOne("SELECT " + COLS + " FROM users WHERE username = ?", UserRepository::map, username);
    }

    public User findById(long id) {
        return Db.queryOne("SELECT " + COLS + " FROM users WHERE id = ?", UserRepository::map, id);
    }
}
