package com.cloudestorage.repository;

import com.cloudestorage.model.ShareLink;
import com.cloudestorage.model.ShareLink.PermissionType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class ShareLinkRepository {

    private static final String COLS =
            "id, token, file_id, permission, expires_at, password_hash, created_by, created_at, revoked, download_count";

    private static ShareLink map(ResultSet rs) throws SQLException {
        long by = rs.getLong("created_by");
        Long createdBy = rs.wasNull() ? null : by;
        return new ShareLink(rs.getLong("id"), rs.getString("token"), rs.getLong("file_id"),
                PermissionType.valueOf(rs.getString("permission")), Db.dt(rs, "expires_at"),
                rs.getString("password_hash"), createdBy, Db.dt(rs, "created_at"),
                rs.getInt("revoked") == 1, rs.getLong("download_count"));
    }

    public ShareLink save(ShareLink l) {
        long id = Db.insert(
                "INSERT INTO share_links (token, file_id, permission, expires_at, password_hash, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                l.getToken(), l.getFileId(), l.getPermission().name(), l.getExpiresAt(), l.getPasswordHash(),
                l.getCreatedBy(), l.getCreatedAt());
        return new ShareLink(id, l.getToken(), l.getFileId(), l.getPermission(), l.getExpiresAt(),
                l.getPasswordHash(), l.getCreatedBy(), l.getCreatedAt(), false, 0);
    }

    public ShareLink findByToken(String token) {
        return Db.queryOne("SELECT " + COLS + " FROM share_links WHERE token = ?", ShareLinkRepository::map, token);
    }

    public ShareLink findById(long id) {
        return Db.queryOne("SELECT " + COLS + " FROM share_links WHERE id = ?", ShareLinkRepository::map, id);
    }

    public List<ShareLink> findByCreator(long userId) {
        return Db.query("SELECT " + COLS + " FROM share_links WHERE created_by = ? AND revoked = 0 ORDER BY created_at DESC",
                ShareLinkRepository::map, userId);
    }

    public void revoke(long id) {
        Db.update("UPDATE share_links SET revoked = 1 WHERE id = ?", id);
    }

    public void revokeByFile(long fileId) {
        Db.update("UPDATE share_links SET revoked = 1 WHERE file_id = ?", fileId);
    }

    public void incrementDownloads(long id) {
        Db.update("UPDATE share_links SET download_count = download_count + 1 WHERE id = ?", id);
    }

    public void deleteByFile(long fileId) {
        Db.update("DELETE FROM share_links WHERE file_id = ?", fileId);
    }
}
