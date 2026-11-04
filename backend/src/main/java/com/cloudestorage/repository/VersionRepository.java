package com.cloudestorage.repository;

import com.cloudestorage.model.FileVersion;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class VersionRepository {

    private static final String COLS = "id, file_id, version_no, stored_filename, file_size, content_type, created_at, created_by";

    private static FileVersion map(ResultSet rs) throws SQLException {
        return new FileVersion(rs.getLong("id"), rs.getLong("file_id"), rs.getInt("version_no"),
                rs.getString("stored_filename"), rs.getLong("file_size"), rs.getString("content_type"),
                Db.dt(rs, "created_at"), rs.getString("created_by"));
    }

    public FileVersion save(FileVersion v) {
        long id = Db.insert(
                "INSERT INTO file_versions (file_id, version_no, stored_filename, file_size, content_type, created_at, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                v.fileId(), v.versionNo(), v.storedFilename(), v.fileSize(), v.contentType(), v.createdAt(), v.createdBy());
        return new FileVersion(id, v.fileId(), v.versionNo(), v.storedFilename(), v.fileSize(),
                v.contentType(), v.createdAt(), v.createdBy());
    }

    public List<FileVersion> findByFile(long fileId) {
        return Db.query("SELECT " + COLS + " FROM file_versions WHERE file_id = ? ORDER BY version_no DESC",
                VersionRepository::map, fileId);
    }

    public FileVersion find(long fileId, int versionNo) {
        return Db.queryOne("SELECT " + COLS + " FROM file_versions WHERE file_id = ? AND version_no = ?",
                VersionRepository::map, fileId, versionNo);
    }

    public int maxVersion(long fileId) {
        return (int) Db.scalarLong("SELECT COALESCE(MAX(version_no), 0) FROM file_versions WHERE file_id = ?", fileId);
    }

    public void deleteByFile(long fileId) {
        Db.update("DELETE FROM file_versions WHERE file_id = ?", fileId);
    }
}
