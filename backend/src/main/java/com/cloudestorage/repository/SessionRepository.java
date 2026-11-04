package com.cloudestorage.repository;

import com.cloudestorage.model.Session;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class SessionRepository {

    private static final String COLS = "id, token, user_id, created_at, expires_at, revoked, ip, user_agent";

    private static Session map(ResultSet rs) throws SQLException {
        return new Session(
                rs.getLong("id"), rs.getString("token"), rs.getLong("user_id"),
                Db.dt(rs, "created_at"), Db.dt(rs, "expires_at"),
                rs.getInt("revoked") == 1, rs.getString("ip"), rs.getString("user_agent"));
    }

    public Session save(Session s) {
        long id = Db.insert(
                "INSERT INTO sessions (token, user_id, created_at, expires_at, revoked, ip, user_agent) VALUES (?, ?, ?, ?, ?, ?, ?)",
                s.getToken(), s.getUserId(), s.getCreatedAt(), s.getExpiresAt(), s.isRevoked(), s.getIp(), s.getUserAgent());
        return new Session(id, s.getToken(), s.getUserId(), s.getCreatedAt(), s.getExpiresAt(),
                s.isRevoked(), s.getIp(), s.getUserAgent());
    }

    public Session findByToken(String token) {
        return Db.queryOne("SELECT " + COLS + " FROM sessions WHERE token = ?", SessionRepository::map, token);
    }

    public List<Session> findActiveByUser(long userId) {
        return Db.query("SELECT " + COLS + " FROM sessions WHERE user_id = ? AND revoked = 0 AND expires_at > ? ORDER BY created_at DESC",
                SessionRepository::map, userId, LocalDateTime.now());
    }

    public void revokeAllForUser(long userId) {
        Db.update("UPDATE sessions SET revoked = 1 WHERE user_id = ?", userId);
    }

    // revocă toate sesiunile userului în afară de cea indicată (după schimbarea parolei)
    public void revokeAllExcept(long userId, String keepToken) {
        Db.update("UPDATE sessions SET revoked = 1 WHERE user_id = ? AND token <> ?", userId, keepToken);
    }

    public void revokeByToken(String token) {
        Db.update("UPDATE sessions SET revoked = 1 WHERE token = ?", token);
    }

    public boolean revokeById(long userId, long sessionId) {
        return Db.update("UPDATE sessions SET revoked = 1 WHERE id = ? AND user_id = ?", sessionId, userId) > 0;
    }
}
