package com.cloudestorage.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Helper minimal peste JDBC: toate query-urile din proiect sunt PreparedStatement
// (parametrii nu sunt niciodată concatenați în SQL => fără SQL injection).
public final class Db {

    private Db() {}

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private static void bind(PreparedStatement stmt, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            int idx = i + 1;
            if (p == null) {
                stmt.setNull(idx, Types.NULL);
            } else if (p instanceof LocalDateTime) {
                stmt.setString(idx, p.toString());
            } else if (p instanceof Boolean) {
                stmt.setInt(idx, ((Boolean) p) ? 1 : 0);
            } else if (p instanceof Long) {
                stmt.setLong(idx, (Long) p);
            } else if (p instanceof Integer) {
                stmt.setInt(idx, (Integer) p);
            } else {
                stmt.setString(idx, p.toString());
            }
        }
    }

    // INSERT => întoarce id-ul generat
    public static long insert(String sql, Object... params) {
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(stmt, params);
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Eroare DB (insert): " + e.getMessage(), e);
        }
    }

    // UPDATE / DELETE => întoarce numărul de rânduri afectate
    public static int update(String sql, Object... params) {
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            bind(stmt, params);
            return stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Eroare DB (update): " + e.getMessage(), e);
        }
    }

    public static <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            bind(stmt, params);
            List<T> out = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    out.add(mapper.map(rs));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Eroare DB (query): " + e.getMessage(), e);
        }
    }

    public static <T> T queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> rows = query(sql, mapper, params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static long scalarLong(String sql, Object... params) {
        Long v = queryOne(sql, rs -> rs.getLong(1), params);
        return v == null ? 0L : v;
    }

    public static LocalDateTime dt(ResultSet rs, String column) throws SQLException {
        String s = rs.getString(column);
        return s == null ? null : LocalDateTime.parse(s);
    }
}
