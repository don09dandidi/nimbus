package com.cloudestorage.repository;

import com.cloudestorage.model.Share;
import com.cloudestorage.model.ShareLink.PermissionType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class ShareRepository {

    private static final String COLS = "id, file_id, owner_id, shared_with_id, permission, created_at";

    private static Share map(ResultSet rs) throws SQLException {
        return new Share(rs.getLong("id"), rs.getLong("file_id"), rs.getLong("owner_id"),
                rs.getLong("shared_with_id"), PermissionType.valueOf(rs.getString("permission")),
                Db.dt(rs, "created_at"));
    }

    public Share save(Share s) {
        long id = Db.insert("INSERT INTO shares (file_id, owner_id, shared_with_id, permission, created_at) VALUES (?, ?, ?, ?, ?)",
                s.fileId(), s.ownerId(), s.sharedWithId(), s.permission().name(), s.createdAt());
        return new Share(id, s.fileId(), s.ownerId(), s.sharedWithId(), s.permission(), s.createdAt());
    }

    public Share findById(long id) {
        return Db.queryOne("SELECT " + COLS + " FROM shares WHERE id = ?", ShareRepository::map, id);
    }

    public Share findByFileAndUser(long fileId, long sharedWithId) {
        return Db.queryOne("SELECT " + COLS + " FROM shares WHERE file_id = ? AND shared_with_id = ?",
                ShareRepository::map, fileId, sharedWithId);
    }

    public List<Share> findByOwner(long ownerId) {
        return Db.query("SELECT " + COLS + " FROM shares WHERE owner_id = ? ORDER BY created_at DESC",
                ShareRepository::map, ownerId);
    }

    public List<Share> findBySharedWith(long userId) {
        return Db.query("SELECT " + COLS + " FROM shares WHERE shared_with_id = ? ORDER BY created_at DESC",
                ShareRepository::map, userId);
    }

    public void delete(long id) {
        Db.update("DELETE FROM shares WHERE id = ?", id);
    }

    public void deleteByFile(long fileId) {
        Db.update("DELETE FROM shares WHERE file_id = ?", fileId);
    }

    public long countByOwner(long ownerId) {
        return Db.scalarLong("SELECT COUNT(*) FROM shares WHERE owner_id = ?", ownerId);
    }

    public long countSharedWith(long userId) {
        return Db.scalarLong("SELECT COUNT(*) FROM shares WHERE shared_with_id = ?", userId);
    }
}
