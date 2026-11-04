package com.cloudestorage.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

// Directorul de lucru curent la rulare (backend/ în dev, /app în container) conține folderul data/
// cu: cloudestorage.sqlite, master.key, files/ (fișiere criptate) și security.log.
public class Database {

    // directorul de date: implicit ./data; suprascris cu variabila de mediu DATA_DIR (ex. volum montat)
    public static final String DATA_DIR = resolveDataDir();
    private static final String DB_PATH = DATA_DIR + "/cloudestorage.sqlite";
    private static final String URL = "jdbc:sqlite:" + DB_PATH;

    private static String resolveDataDir() {
        String v = System.getProperty("cloudestorage.dataDir");
        if (v == null || v.isBlank()) v = System.getenv("DATA_DIR");
        return v == null || v.isBlank() ? "data" : v;
    }

    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(URL);
        try (Statement s = conn.createStatement()) {
            s.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    // idempotent: sigur de rulat la fiecare pornire; migrează și baze de date create de versiuni anterioare
    public static void initSchema() {
        try {
            Files.createDirectories(Path.of(DATA_DIR));
        } catch (IOException e) {
            throw new RuntimeException("Nu s-a putut crea directorul bazei de date: " + e.getMessage(), e);
        }

        String[] statements = {
                """
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT UNIQUE NOT NULL,
                    password_hash TEXT NOT NULL,
                    two_factor_secret TEXT,
                    created_at TEXT NOT NULL
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS folders (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    owner_id INTEGER NOT NULL,
                    name TEXT NOT NULL,
                    parent_id INTEGER,
                    created_at TEXT NOT NULL,
                    deleted_at TEXT,
                    FOREIGN KEY (owner_id) REFERENCES users(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS file_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    owner_id INTEGER NOT NULL,
                    original_filename TEXT NOT NULL,
                    stored_filename TEXT NOT NULL,
                    file_size INTEGER NOT NULL,
                    content_type TEXT,
                    uploaded_at TEXT NOT NULL,
                    deleted_at TEXT,
                    FOREIGN KEY (owner_id) REFERENCES users(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS file_versions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    file_id INTEGER NOT NULL,
                    version_no INTEGER NOT NULL,
                    stored_filename TEXT NOT NULL,
                    file_size INTEGER NOT NULL,
                    content_type TEXT,
                    created_at TEXT NOT NULL,
                    created_by TEXT,
                    UNIQUE (file_id, version_no),
                    FOREIGN KEY (file_id) REFERENCES file_records(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS sessions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    token TEXT UNIQUE NOT NULL,
                    user_id INTEGER NOT NULL,
                    created_at TEXT NOT NULL,
                    expires_at TEXT NOT NULL,
                    revoked INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY (user_id) REFERENCES users(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS shares (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    file_id INTEGER NOT NULL,
                    owner_id INTEGER NOT NULL,
                    shared_with_id INTEGER NOT NULL,
                    permission TEXT NOT NULL DEFAULT 'READ',
                    created_at TEXT NOT NULL,
                    UNIQUE (file_id, shared_with_id),
                    FOREIGN KEY (file_id) REFERENCES file_records(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS share_links (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    token TEXT UNIQUE NOT NULL,
                    file_id INTEGER NOT NULL,
                    permission TEXT NOT NULL,
                    expires_at TEXT,
                    password_hash TEXT,
                    FOREIGN KEY (file_id) REFERENCES file_records(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS comments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    file_id INTEGER NOT NULL,
                    user_id INTEGER NOT NULL,
                    text TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (file_id) REFERENCES file_records(id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS notifications (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL,
                    type TEXT NOT NULL,
                    text TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    is_read INTEGER NOT NULL DEFAULT 0
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS known_devices (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL,
                    fingerprint TEXT NOT NULL,
                    first_seen TEXT NOT NULL,
                    last_seen TEXT NOT NULL,
                    last_ip TEXT,
                    UNIQUE (user_id, fingerprint)
                )
                """
        };

        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // WAL: cititorii nu blochează scriitorul (mai multe request-uri simultane)
            stmt.execute("PRAGMA journal_mode = WAL");
            for (String sql : statements) {
                stmt.execute(sql);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Eroare la inițializarea schemei bazei de date: " + e.getMessage(), e);
        }

        // migrări pentru baze de date create de versiuni anterioare (SQLite nu are ADD COLUMN IF NOT EXISTS)
        tryAddColumn("users", "two_factor_enabled INTEGER NOT NULL DEFAULT 0");
        tryAddColumn("file_records", "deleted_at TEXT");
        tryAddColumn("file_records", "folder_id INTEGER");
        tryAddColumn("sessions", "ip TEXT");
        tryAddColumn("sessions", "user_agent TEXT");
        tryAddColumn("share_links", "created_by INTEGER");
        tryAddColumn("share_links", "created_at TEXT");
        tryAddColumn("share_links", "revoked INTEGER NOT NULL DEFAULT 0");
        tryAddColumn("share_links", "download_count INTEGER NOT NULL DEFAULT 0");
    }

    private static void tryAddColumn(String table, String columnDef) {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + columnDef);
        } catch (SQLException e) {
            // coloana există deja — normal la pornirile ulterioare
        }
    }
}
