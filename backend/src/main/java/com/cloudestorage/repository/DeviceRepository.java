package com.cloudestorage.repository;

import java.time.LocalDateTime;

// dispozitive cunoscute per utilizator (amprentă = hash(User-Agent)) — baza notificării "login de pe dispozitiv nou"
public class DeviceRepository {

    public boolean exists(long userId, String fingerprint) {
        return Db.scalarLong("SELECT COUNT(*) FROM known_devices WHERE user_id = ? AND fingerprint = ?",
                userId, fingerprint) > 0;
    }

    public long countForUser(long userId) {
        return Db.scalarLong("SELECT COUNT(*) FROM known_devices WHERE user_id = ?", userId);
    }

    public void insert(long userId, String fingerprint, String ip) {
        LocalDateTime now = LocalDateTime.now();
        Db.insert("INSERT INTO known_devices (user_id, fingerprint, first_seen, last_seen, last_ip) VALUES (?, ?, ?, ?, ?)",
                userId, fingerprint, now, now, ip);
    }

    public void touch(long userId, String fingerprint, String ip) {
        Db.update("UPDATE known_devices SET last_seen = ?, last_ip = ? WHERE user_id = ? AND fingerprint = ?",
                LocalDateTime.now(), ip, userId, fingerprint);
    }
}
