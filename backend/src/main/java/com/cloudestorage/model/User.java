package com.cloudestorage.model;

import org.mindrot.jbcrypt.BCrypt;

import java.time.LocalDateTime;

// imutabil: schimbarea parolei / a stării 2FA produce o stare nouă în DB, nu o mutație a obiectului
public class User {
    private final Long id;
    private final String username;
    private final String passwordHash;
    private final String twoFactorSecret; // criptat cu cheia master (vezi TwoFactorService)
    private final boolean twoFactorEnabled;
    private final LocalDateTime createdAt;

    public User(Long id, String username, String passwordHash, String twoFactorSecret,
                boolean twoFactorEnabled, LocalDateTime createdAt) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.twoFactorSecret = twoFactorSecret;
        this.twoFactorEnabled = twoFactorEnabled;
        this.createdAt = createdAt;
    }

    public User(Long id, String username, String passwordHash, String twoFactorSecret, LocalDateTime createdAt) {
        this(id, username, passwordHash, twoFactorSecret, false, createdAt);
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getTwoFactorSecret() { return twoFactorSecret; }
    public boolean isTwoFactorEnabled() { return twoFactorEnabled; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public boolean checkPassword(String plainPassword) {
        return BCrypt.checkpw(plainPassword, this.passwordHash);
    }
}
