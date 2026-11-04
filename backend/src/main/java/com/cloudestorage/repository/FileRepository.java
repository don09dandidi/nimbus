package com.cloudestorage.repository;

import com.cloudestorage.model.FileRecord;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class FileRepository {

    private static final String COLS =
            "id, owner_id, original_filename, stored_filename, file_size, content_type, uploaded_at, deleted_at, folder_id";

    private static FileRecord map(ResultSet rs) throws SQLException {
        long folder = rs.getLong("folder_id");
        Long folderId = rs.wasNull() ? null : folder;
        return new FileRecord(
                rs.getLong("id"), rs.getLong("owner_id"), rs.getString("original_filename"),
                rs.getString("stored_filename"), rs.getLong("file_size"), rs.getString("content_type"),
                Db.dt(rs, "uploaded_at"), Db.dt(rs, "deleted_at"), folderId);
    }

    public FileRecord save(FileRecord f) {
        long id = Db.insert(
                "INSERT INTO file_records (owner_id, original_filename, stored_filename, file_size, content_type, uploaded_at, folder_id) VALUES (?, ?, ?, ?, ?, ?, ?)",
                f.getOwnerId(), f.getOriginalFilename(), f.getStoredFilename(), f.getFileSize(),
                f.getContentType(), f.getUploadedAt(), f.getFolderId());
        return new FileRecord(id, f.getOwnerId(), f.getOriginalFilename(), f.getStoredFilename(),
                f.getFileSize(), f.getContentType(), f.getUploadedAt(), null, f.getFolderId());
    }

    // doar fișiere ne-șterse (coșul se citește cu findById(id, true) / findTrashByOwner)
    public FileRecord findById(long id) {
        return Db.queryOne("SELECT " + COLS + " FROM file_records WHERE id = ? AND deleted_at IS NULL", FileRepository::map, id);
    }

    public FileRecord findByIdIncludingDeleted(long id) {
        return Db.queryOne("SELECT " + COLS + " FROM file_records WHERE id = ?", FileRepository::map, id);
    }

    public List<FileRecord> findByOwner(long ownerId) {
        return Db.query("SELECT " + COLS + " FROM file_records WHERE owner_id = ? AND deleted_at IS NULL ORDER BY uploaded_at DESC",
                FileRepository::map, ownerId);
    }

    public List<FileRecord> findTrashByOwner(long ownerId) {
        return Db.query("SELECT " + COLS + " FROM file_records WHERE owner_id = ? AND deleted_at IS NOT NULL ORDER BY deleted_at DESC",
                FileRepository::map, ownerId);
    }

    public List<FileRecord> findByFolder(long folderId) {
        return Db.query("SELECT " + COLS + " FROM file_records WHERE folder_id = ?", FileRepository::map, folderId);
    }

    public void softDelete(long id) {
        Db.update("UPDATE file_records SET deleted_at = ? WHERE id = ?", LocalDateTime.now(), id);
    }

    public void restore(long id, Long newFolderId) {
        Db.update("UPDATE file_records SET deleted_at = NULL, folder_id = ? WHERE id = ?", newFolderId, id);
    }

    public void moveToFolder(long id, Long folderId) {
        Db.update("UPDATE file_records SET folder_id = ? WHERE id = ?", folderId, id);
    }

    public void rename(long id, String newName) {
        Db.update("UPDATE file_records SET original_filename = ? WHERE id = ?", newName, id);
    }

    // actualizează starea "curentă" a fișierului la o versiune nouă
    public void updateCurrentContent(long id, String storedFilename, long size, String contentType) {
        Db.update("UPDATE file_records SET stored_filename = ?, file_size = ?, content_type = ?, uploaded_at = ? WHERE id = ?",
                storedFilename, size, contentType, LocalDateTime.now(), id);
    }

    public void deleteRow(long id) {
        Db.update("DELETE FROM file_records WHERE id = ?", id);
    }

    // spațiul ocupat = suma tuturor versiunilor stocate + fișierele vechi fără rând de versiune (coșul inclus: încă e pe disc)
    public long storageUsedByOwner(long ownerId) {
        return Db.scalarLong(
                "SELECT COALESCE((SELECT SUM(v.file_size) FROM file_versions v JOIN file_records f ON f.id = v.file_id WHERE f.owner_id = ?), 0)"
                        + " + COALESCE((SELECT SUM(f.file_size) FROM file_records f WHERE f.owner_id = ?"
                        + " AND NOT EXISTS (SELECT 1 FROM file_versions v WHERE v.file_id = f.id)), 0)",
                ownerId, ownerId);
    }
}
