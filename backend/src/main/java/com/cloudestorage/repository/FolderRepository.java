package com.cloudestorage.repository;

import com.cloudestorage.model.Folder;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class FolderRepository {

    private static final String COLS = "id, owner_id, name, parent_id, created_at, deleted_at";

    private static Folder map(ResultSet rs) throws SQLException {
        long parent = rs.getLong("parent_id");
        Long parentId = rs.wasNull() ? null : parent;
        return new Folder(rs.getLong("id"), rs.getLong("owner_id"), rs.getString("name"), parentId,
                Db.dt(rs, "created_at"), Db.dt(rs, "deleted_at"));
    }

    public Folder save(Folder f) {
        long id = Db.insert("INSERT INTO folders (owner_id, name, parent_id, created_at) VALUES (?, ?, ?, ?)",
                f.ownerId(), f.name(), f.parentId(), f.createdAt());
        return new Folder(id, f.ownerId(), f.name(), f.parentId(), f.createdAt(), null);
    }

    public Folder findById(long id) {
        return Db.queryOne("SELECT " + COLS + " FROM folders WHERE id = ?", FolderRepository::map, id);
    }

    // toate folderele userului, inclusiv cele din coș (ierarhia se calculează în serviciu)
    public List<Folder> findAllByOwner(long ownerId) {
        return Db.query("SELECT " + COLS + " FROM folders WHERE owner_id = ? ORDER BY name COLLATE NOCASE",
                FolderRepository::map, ownerId);
    }

    public void softDelete(long id) {
        Db.update("UPDATE folders SET deleted_at = ? WHERE id = ?", LocalDateTime.now(), id);
    }

    public void restore(long id, Long newParentId) {
        Db.update("UPDATE folders SET deleted_at = NULL, parent_id = ? WHERE id = ?", newParentId, id);
    }

    public void deleteRow(long id) {
        Db.update("DELETE FROM folders WHERE id = ?", id);
    }

    public void rename(long id, String name) {
        Db.update("UPDATE folders SET name = ? WHERE id = ?", name, id);
    }
}
