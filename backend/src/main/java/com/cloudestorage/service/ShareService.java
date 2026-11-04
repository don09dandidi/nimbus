package com.cloudestorage.service;

import com.cloudestorage.model.FileRecord;
import com.cloudestorage.model.Share;
import com.cloudestorage.model.ShareLink;
import com.cloudestorage.model.ShareLink.PermissionType;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.NotificationRepository;
import com.cloudestorage.repository.ShareLinkRepository;
import com.cloudestorage.repository.ShareRepository;
import com.cloudestorage.repository.UserRepository;
import com.cloudestorage.util.Http;
import org.mindrot.jbcrypt.BCrypt;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

// Partajare cu control de acces: (1) direct către alt utilizator (READ/WRITE) și
// (2) link public cu expirare, parolă opțională și permisiune READ/WRITE.
public class ShareService {

    public static final int MAX_LINK_HOURS = 24 * 30;
    public static final int MIN_LINK_PASSWORD = 6;

    private final FileService fileService;
    private final ShareRepository shares;
    private final ShareLinkRepository links;
    private final UserRepository users;
    private final NotificationRepository notifications;
    private final SecurityLogger securityLog;
    private final LoginRateLimiter linkLimiter;
    private final SecureRandom random = new SecureRandom();

    public ShareService(FileService fileService, ShareRepository shares, ShareLinkRepository links,
                        UserRepository users, NotificationRepository notifications,
                        SecurityLogger securityLog, LoginRateLimiter linkLimiter) {
        this.fileService = fileService;
        this.shares = shares;
        this.links = links;
        this.users = users;
        this.notifications = notifications;
        this.securityLog = securityLog;
        this.linkLimiter = linkLimiter;
    }

    public static PermissionType parsePermission(String raw) {
        if (raw == null || raw.isBlank()) return PermissionType.READ;
        try {
            return PermissionType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new InvalidInputException("Permisiune invalidă (READ sau WRITE)");
        }
    }

    // ===================== partajare către utilizatori =====================

    public Share shareWithUser(User owner, long fileId, String targetUsername, PermissionType permission, String ip) {
        FileRecord file = fileService.requireAccess(owner, fileId, FileService.Access.OWNER);
        String name = targetUsername == null ? "" : targetUsername.trim();
        if (name.isEmpty()) {
            throw new InvalidInputException("Introdu username-ul destinatarului");
        }
        User target = users.findByUsername(name);
        if (target == null) {
            throw new ApiException(404, "Nu există niciun utilizator cu acest username");
        }
        if (target.getId().equals(owner.getId())) {
            throw new InvalidInputException("Nu poți partaja un fișier cu tine însuți");
        }
        if (shares.findByFileAndUser(file.getId(), target.getId()) != null) {
            throw new ApiException(409, "Fișierul este deja partajat cu acest utilizator");
        }
        Share saved = shares.save(new Share(null, file.getId(), owner.getId(), target.getId(), permission, LocalDateTime.now()));
        notifications.create(target.getId(), "share",
                owner.getUsername() + " a partajat cu tine „" + file.getOriginalFilename() + "” (" + permission + ")");
        securityLog.log("SHARE_CREATED", owner.getId(), ip, "fileId=" + file.getId() + " with=" + target.getId() + " perm=" + permission);
        return saved;
    }

    // partajările create de mine (doar pentru fișiere încă existente)
    public List<Map<String, Object>> listSharedByMe(User owner) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Share s : shares.findByOwner(owner.getId())) {
            FileRecord f = fileService.findVisible(s.fileId());
            User target = users.findById(s.sharedWithId());
            if (f == null || target == null) continue;
            out.add(Http.obj("id", s.id(), "fileId", f.getId(), "name", f.getOriginalFilename(),
                    "size", f.getFileSize(), "contentType", f.getContentType(),
                    "sharedWith", target.getUsername(), "permission", s.permission().name(),
                    "sharedAt", s.createdAt().toString()));
        }
        return out;
    }

    public List<Map<String, Object>> listSharedWithMe(User me) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Share s : shares.findBySharedWith(me.getId())) {
            FileRecord f = fileService.findVisible(s.fileId());
            User owner = users.findById(s.ownerId());
            if (f == null || owner == null) continue;
            out.add(Http.obj("id", s.id(), "fileId", f.getId(), "name", f.getOriginalFilename(),
                    "size", f.getFileSize(), "contentType", f.getContentType(),
                    "owner", owner.getUsername(), "permission", s.permission().name(),
                    "sharedAt", s.createdAt().toString()));
        }
        return out;
    }

    // revocare: proprietarul retrage accesul sau destinatarul renunță la el
    public void revokeShare(User user, long shareId, String ip) {
        Share s = shares.findById(shareId);
        if (s == null || (s.ownerId() != user.getId() && s.sharedWithId() != user.getId())) {
            throw new ApiException(404, "Partajare inexistentă");
        }
        shares.delete(s.id());
        securityLog.log("SHARE_REVOKED", user.getId(), ip, "fileId=" + s.fileId() + " shareId=" + s.id());
    }

    // ===================== link-uri publice =====================

    public ShareLink createLink(User owner, long fileId, Integer expiresInHours, String password,
                                PermissionType permission, String ip) {
        FileRecord file = fileService.requireAccess(owner, fileId, FileService.Access.OWNER);
        int hours = expiresInHours == null ? 24 : expiresInHours;
        if (hours < 1 || hours > MAX_LINK_HOURS) {
            throw new InvalidInputException("Expirarea trebuie să fie între 1 oră și " + MAX_LINK_HOURS + " ore");
        }
        String hash = null;
        if (password != null && !password.isEmpty()) {
            if (password.length() < MIN_LINK_PASSWORD) {
                throw new InvalidInputException("Parola link-ului trebuie să aibă cel puțin " + MIN_LINK_PASSWORD + " caractere");
            }
            if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > PasswordPolicy.MAX_BYTES) {
                throw new InvalidInputException("Parola link-ului este prea lungă");
            }
            hash = BCrypt.hashpw(password, BCrypt.gensalt());
        }
        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        LocalDateTime now = LocalDateTime.now();
        ShareLink saved = links.save(new ShareLink(null, token, file.getId(), permission,
                now.plusHours(hours), hash, owner.getId(), now, false, 0));
        securityLog.log("LINK_CREATED", owner.getId(), ip,
                "fileId=" + file.getId() + " perm=" + permission + " hours=" + hours + " password=" + (hash != null));
        return saved;
    }

    public List<Map<String, Object>> listLinks(User owner) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ShareLink l : links.findByCreator(owner.getId())) {
            FileRecord f = fileService.findVisible(l.getFileId());
            if (f == null) continue;
            out.add(Http.obj("id", l.getId(), "token", l.getToken(), "fileId", f.getId(),
                    "name", f.getOriginalFilename(), "permission", l.getPermission().name(),
                    "expiresAt", l.getExpiresAt() == null ? null : l.getExpiresAt().toString(),
                    "expired", l.isExpired(), "passwordProtected", l.getPasswordHash() != null,
                    "downloads", l.getDownloadCount(), "createdAt", l.getCreatedAt() == null ? null : l.getCreatedAt().toString()));
        }
        return out;
    }

    public void revokeLink(User owner, long linkId, String ip) {
        ShareLink l = links.findById(linkId);
        if (l == null || l.getCreatedBy() == null || l.getCreatedBy().longValue() != owner.getId().longValue()) {
            throw new ApiException(404, "Link inexistent");
        }
        links.revoke(l.getId());
        securityLog.log("LINK_REVOKED", owner.getId(), ip, "linkId=" + l.getId());
    }

    // ----- acces public (fără cont) -----

    public ShareLink requireUsableLink(String token) {
        ShareLink l = token == null ? null : links.findByToken(token);
        if (l == null || !l.isUsable() || fileService.findVisible(l.getFileId()) == null) {
            throw new ApiException(404, "Link invalid sau expirat");
        }
        return l;
    }

    public FileRecord linkedFile(ShareLink link) {
        FileRecord f = fileService.findVisible(link.getFileId());
        if (f == null) throw new ApiException(404, "Link invalid sau expirat");
        return f;
    }

    // verifică parola link-ului, cu limitare de încercări per (link, IP)
    public void checkLinkPassword(ShareLink link, String password, String ip) {
        if (link.getPasswordHash() == null) return;
        String key = "link:" + link.getToken() + ":" + ip;
        long locked = linkLimiter.secondsLocked(key);
        if (locked > 0) {
            securityLog.log("LINK_LOCKED", null, ip, "linkId=" + link.getId());
            throw new ApiException(429, "Prea multe încercări. Încearcă din nou peste " + (locked / 60 + 1) + " minute");
        }
        if (password == null || !BCrypt.checkpw(password, link.getPasswordHash())) {
            linkLimiter.recordFailure(key);
            securityLog.log("LINK_PASSWORD_FAILED", null, ip, "linkId=" + link.getId());
            throw new ApiException(401, "Parolă incorectă");
        }
        linkLimiter.recordSuccess(key);
    }

    public void recordLinkDownload(ShareLink link, String ip) {
        links.incrementDownloads(link.getId());
        securityLog.log("LINK_ACCESS", null, ip, "linkId=" + link.getId() + " fileId=" + link.getFileId());
    }

    public static Duration remaining(ShareLink l) {
        return l.getExpiresAt() == null ? null : Duration.between(LocalDateTime.now(), l.getExpiresAt());
    }
}
