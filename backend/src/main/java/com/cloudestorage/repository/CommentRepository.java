package com.cloudestorage.repository;

import com.cloudestorage.model.Comment;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class CommentRepository {

    private static Comment map(ResultSet rs) throws SQLException {
        return new Comment(rs.getLong("id"), rs.getLong("file_id"), rs.getLong("user_id"),
                rs.getString("username"), rs.getString("text"), Db.dt(rs, "created_at"));
    }

    public Comment save(long fileId, long userId, String username, String text) {
        LocalDateTime now = LocalDateTime.now();
        long id = Db.insert("INSERT INTO comments (file_id, user_id, text, created_at) VALUES (?, ?, ?, ?)",
                fileId, userId, text, now);
        return new Comment(id, fileId, userId, username, text, now);
    }

    public List<Comment> findByFile(long fileId) {
        return Db.query(
                "SELECT c.id, c.file_id, c.user_id, u.username, c.text, c.created_at FROM comments c JOIN users u ON u.id = c.user_id WHERE c.file_id = ? ORDER BY c.created_at ASC",
                CommentRepository::map, fileId);
    }

    public void deleteByFile(long fileId) {
        Db.update("DELETE FROM comments WHERE file_id = ?", fileId);
    }
}
