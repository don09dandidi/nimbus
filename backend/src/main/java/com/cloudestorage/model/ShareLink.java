package com.cloudestorage.model;

import java.time.LocalDateTime;

// link public de partajare: token aleatoriu, expirare, parolă opțională (hash BCrypt), permisiune READ/WRITE
public class ShareLink {
    public enum PermissionType { READ, WRITE }

    private final Long id;
    private final String token;
    private final long fileId;
    private final PermissionType permission;
    private final LocalDateTime expiresAt;
    private final String passwordHash;
    private final Long createdBy;
    private final LocalDateTime createdAt;
    private final boolean revoked;
    private final long downloadCount;

    public ShareLink(Long id, String token, long fileId, PermissionType permission,
                     LocalDateTime expiresAt, String passwordHash, Long createdBy,
                     LocalDateTime createdAt, boolean revoked, long downloadCount) {
        this.id = id;
        this.token = token;
        this.fileId = fileId;
        this.permission = permission;
        this.expiresAt = expiresAt;
        this.passwordHash = passwordHash;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.revoked = revoked;
        this.downloadCount = downloadCount;
    }

    public Long getId() { return id; }
    public String getToken() { return token; }
    public long getFileId() { return fileId; }
    public PermissionType getPermission() { return permission; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public String getPasswordHash() { return passwordHash; }
    public Long getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean isRevoked() { return revoked; }
    public long getDownloadCount() { return downloadCount; }

    public boolean isExpired() {
        return expiresAt != null && LocalDateTime.now().isAfter(expiresAt);
    }

    public boolean isUsable() {
        return !revoked && !isExpired();
    }
}
