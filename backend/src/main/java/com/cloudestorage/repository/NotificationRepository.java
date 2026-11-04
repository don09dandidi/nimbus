package com.cloudestorage.repository;

import com.cloudestorage.model.Notification;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class NotificationRepository {

    private static Notification map(ResultSet rs) throws SQLException {
        return new Notification(rs.getLong("id"), rs.getLong("user_id"), rs.getString("type"),
                rs.getString("text"), Db.dt(rs, "created_at"), rs.getInt("is_read") == 1);
    }

    public void create(long userId, String type, String text) {
        Db.insert("INSERT INTO notifications (user_id, type, text, created_at) VALUES (?, ?, ?, ?)",
                userId, type, text, LocalDateTime.now());
    }

    public List<Notification> findByUser(long userId, int limit) {
        return Db.query("SELECT id, user_id, type, text, created_at, is_read FROM notifications WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT ?",
                NotificationRepository::map, userId, limit);
    }

    public void markRead(long userId, long id) {
        Db.update("UPDATE notifications SET is_read = 1 WHERE id = ? AND user_id = ?", id, userId);
    }

    public void markAllRead(long userId) {
        Db.update("UPDATE notifications SET is_read = 1 WHERE user_id = ?", userId);
    }

    // evită notificări duplicate (ex. "spațiu aproape plin") într-o fereastră de timp
    public boolean existsRecent(long userId, String type, LocalDateTime since) {
        return Db.scalarLong("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND type = ? AND created_at > ?",
                userId, type, since) > 0;
    }
}
