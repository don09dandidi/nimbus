package com.cloudestorage.service;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.model.FileRecord;
import com.cloudestorage.model.FileVersion;
import com.cloudestorage.model.Folder;
import com.cloudestorage.model.Share;
import com.cloudestorage.model.ShareLink.PermissionType;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.CommentRepository;
import com.cloudestorage.repository.FileRepository;
import com.cloudestorage.repository.FolderRepository;
import com.cloudestorage.repository.NotificationRepository;
import com.cloudestorage.repository.ShareLinkRepository;
import com.cloudestorage.repository.ShareRepository;
import com.cloudestorage.repository.UserRepository;
import com.cloudestorage.repository.VersionRepository;
import com.cloudestorage.util.Http;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// Orchestrează fișierele: validare -> criptare -> stocare -> metadate, versiuni, coș, control de acces.
public class FileService {

    public enum Access {
        NONE, READ, WRITE, OWNER;

        public boolean atLeast(Access other) {
            return this.ordinal() >= other.ordinal();
        }
    }

    private static final long SEARCH_MAX_CONTENT_BYTES = 1024 * 1024;
    private static final int SEARCH_MAX_CONTENT_SCANS = 100;

    private final FileRepository files;
    private final VersionRepository versions;
    private final FolderRepository folders;
    private final FolderService folderService;
    private final ShareRepository shares;
    private final ShareLinkRepository links;
    private final CommentRepository comments;
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final EncryptionService encryption;
    private final FileStorageService storage;
    private final FileTypeValidator validator;
    private final SecurityLogger securityLog;

    public FileService(FileRepository files, VersionRepository versions, FolderRepository folders,
                       FolderService folderService, ShareRepository shares, ShareLinkRepository links,
                       CommentRepository comments, NotificationRepository notifications, UserRepository users,
                       EncryptionService encryption, FileStorageService storage,
                       FileTypeValidator validator, SecurityLogger securityLog) {
        this.files = files;
        this.versions = versions;
        this.folders = folders;
        this.folderService = folderService;
        this.shares = shares;
        this.links = links;
        this.comments = comments;
        this.notifications = notifications;
        this.users = users;
        this.encryption = encryption;
        this.storage = storage;
        this.validator = validator;
        this.securityLog = securityLog;
    }

    // ===================== control de acces =====================

    // fișier existent, ne-șters și neascuns de un folder din coș; altfel null
    public FileRecord findVisible(long fileId) {
        FileRecord f = files.findById(fileId);
        if (f == null) return null;
        if (f.getFolderId() != null && folderService.hiddenIds(f.getOwnerId()).contains(f.getFolderId())) {
            return null;
        }
        return f;
    }

    public Access accessFor(User user, FileRecord f) {
        if (f.getOwnerId() == user.getId()) return Access.OWNER;
        Share s = shares.findByFileAndUser(f.getId(), user.getId());
        if (s == null) return Access.NONE;
        return s.permission() == PermissionType.WRITE ? Access.WRITE : Access.READ;
    }

    // 404 dacă fișierul nu există sau utilizatorul nu are nicio legătură cu el (nu dezvăluim existența); 403 dacă are prea puține drepturi
    public FileRecord requireAccess(User user, long fileId, Access min) {
        FileRecord f = findVisible(fileId);
        Access a = f == null ? Access.NONE : accessFor(user, f);
        if (a == Access.NONE) {
            throw new ApiException(404, "Fișier inexistent");
        }
        if (!a.atLeast(min)) {
            throw new ApiException(403, "Nu ai permisiunea necesară pentru această acțiune");
        }
        return f;
    }

    // ===================== upload / versiuni =====================

    public static String sanitizeFilename(String raw) {
        String name = raw == null ? "" : raw;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.replaceAll("\\p{Cntrl}", "").trim();
        if (name.length() > 255) name = name.substring(0, 255);
        return name.isEmpty() ? "fisier" : name;
    }

    public FileRecord upload(User user, String rawName, byte[] data, Long folderId, String ip) {
        String name = sanitizeFilename(rawName);
        if (data.length == 0) {
            throw new InvalidInputException("Fișierul este gol");
        }
        if (folderId != null) {
            folderService.requireVisibleOwned(user, folderId);
        }
        String type = validator.validateAndDetect(name, data);
        checkQuota(user.getId(), data.length);

        String stored = storeEncrypted(data);
        LocalDateTime now = LocalDateTime.now();
        FileRecord saved = files.save(new FileRecord(null, user.getId(), name, stored, data.length, type, now, null, folderId));
        versions.save(new FileVersion(null, saved.getId(), 1, stored, data.length, type, now, user.getUsername()));

        securityLog.log("FILE_UPLOAD", user.getId(), ip, "fileId=" + saved.getId() + " size=" + data.length);
        storageWarning(user.getId());
        return saved;
    }

    // versiune nouă pentru un fișier existent; actorLabel = cine a încărcat (username sau "link public")
    public FileVersion addVersion(FileRecord file, byte[] data, String actorLabel, User actorOrNull, String ip) {
        if (data.length == 0) {
            throw new InvalidInputException("Fișierul este gol");
        }
        String type = validator.validateAndDetect(file.getOriginalFilename(), data);
        checkQuota(file.getOwnerId(), data.length);
        ensureInitialVersion(file);

        String stored = storeEncrypted(data);
        int next = versions.maxVersion(file.getId()) + 1;
        LocalDateTime now = LocalDateTime.now();
        FileVersion v = versions.save(new FileVersion(null, file.getId(), next, stored, data.length, type, now, actorLabel));
        files.updateCurrentContent(file.getId(), stored, data.length, type);

        Long actorId = actorOrNull == null ? null : actorOrNull.getId();
        securityLog.log("FILE_NEW_VERSION", actorId, ip, "fileId=" + file.getId() + " v=" + next + " by=" + actorLabel);
        if (actorOrNull == null || actorOrNull.getId() != file.getOwnerId()) {
            notifications.create(file.getOwnerId(), "share",
                    actorLabel + " a încărcat o versiune nouă (v" + next + ") a fișierului „" + file.getOriginalFilename() + "”");
        }
        storageWarning(file.getOwnerId());
        return v;
    }

    public FileVersion restoreVersion(User user, FileRecord file, int versionNo) {
        FileVersion old = versions.find(file.getId(), versionNo);
        if (old == null) {
            throw new ApiException(404, "Versiune inexistentă");
        }
        ensureInitialVersion(file);
        int next = versions.maxVersion(file.getId()) + 1;
        // nu copiem datele: noua versiune referă același fișier criptat
        FileVersion v = versions.save(new FileVersion(null, file.getId(), next, old.storedFilename(),
                old.fileSize(), old.contentType(), LocalDateTime.now(),
                user.getUsername() + " (restaurare v" + versionNo + ")"));
        files.updateCurrentContent(file.getId(), old.storedFilename(), old.fileSize(), old.contentType());
        return v;
    }

    // fișiere încărcate înainte de introducerea versionării nu au rând în file_versions: îl creăm la nevoie
    public List<FileVersion> listVersions(FileRecord file) {
        ensureInitialVersion(file);
        return versions.findByFile(file.getId());
    }

    public FileVersion getVersion(FileRecord file, int versionNo) {
        ensureInitialVersion(file);
        FileVersion v = versions.find(file.getId(), versionNo);
        if (v == null) throw new ApiException(404, "Versiune inexistentă");
        return v;
    }

    private void ensureInitialVersion(FileRecord file) {
        if (versions.maxVersion(file.getId()) == 0) {
            versions.save(new FileVersion(null, file.getId(), 1, file.getStoredFilename(), file.getFileSize(),
                    file.getContentType(), file.getUploadedAt(), "—"));
        }
    }

    public byte[] readCurrent(FileRecord f) {
        return encryption.decrypt(storage.retrieve(f.getStoredFilename()));
    }

    public byte[] readVersion(FileVersion v) {
        return encryption.decrypt(storage.retrieve(v.storedFilename()));
    }

    private String storeEncrypted(byte[] plain) {
        String stored = UUID.randomUUID().toString();
        storage.store(stored, encryption.encrypt(plain));
        return stored;
    }

    // ===================== cotă de stocare =====================

    public long storageUsed(long ownerId) {
        return files.storageUsedByOwner(ownerId);
    }

    private void checkQuota(long ownerId, long incoming) {
        if (storageUsed(ownerId) + incoming > AppConfig.STORAGE_LIMIT_BYTES) {
            throw new ApiException(413, "Spațiu de stocare insuficient");
        }
    }

    private void storageWarning(long ownerId) {
        long used = storageUsed(ownerId);
        long limit = AppConfig.STORAGE_LIMIT_BYTES;
        if (used * 100 >= limit * 90 && !notifications.existsRecent(ownerId, "storage", LocalDateTime.now().minusHours(24))) {
            notifications.create(ownerId, "storage", "Spațiu aproape plin: " + (used * 100 / limit) + "% din cota ta este utilizată");
        }
    }

    // ===================== liste, mutare, redenumire =====================

    public List<FileRecord> listVisible(User user) {
        Set<Long> hidden = folderService.hiddenIds(user.getId());
        List<FileRecord> out = new ArrayList<>();
        for (FileRecord f : files.findByOwner(user.getId())) {
            if (f.getFolderId() == null || !hidden.contains(f.getFolderId())) out.add(f);
        }
        return out;
    }

    public void move(User user, long fileId, Long folderId) {
        FileRecord f = requireAccess(user, fileId, Access.OWNER);
        if (folderId != null) folderService.requireVisibleOwned(user, folderId);
        files.moveToFolder(f.getId(), folderId);
    }

    public void rename(User user, long fileId, String rawName) {
        FileRecord f = requireAccess(user, fileId, Access.OWNER);
        String newName = FolderService.cleanName(rawName, "Numele fișierului");
        // extensia nu poate fi schimbată într-una blocată
        validator.validateAndDetect(newName, readCurrent(f));
        files.rename(f.getId(), newName);
    }

    // ===================== coș =====================

    public void trashFile(User user, long fileId) {
        FileRecord f = requireAccess(user, fileId, Access.OWNER);
        files.softDelete(f.getId());
    }

    public void restoreFile(User user, long fileId) {
        FileRecord f = files.findByIdIncludingDeleted(fileId);
        if (f == null || f.getOwnerId() != user.getId() || f.getDeletedAt() == null) {
            throw new ApiException(404, "Fișier inexistent în coș");
        }
        Long folder = f.getFolderId();
        if (folder != null && folderService.hiddenIds(user.getId()).contains(folder)) {
            folder = null; // folderul e încă în coș: restaurăm în rădăcină
        }
        files.restore(f.getId(), folder);
    }

    public void permanentDeleteFile(User user, long fileId) {
        FileRecord f = files.findByIdIncludingDeleted(fileId);
        if (f == null || f.getOwnerId() != user.getId() || f.getDeletedAt() == null) {
            throw new ApiException(404, "Fișier inexistent în coș");
        }
        destroyFile(f);
    }

    public void permanentDeleteFolder(User user, long folderId) {
        folderService.requireTrashedOwned(user, folderId);
        Set<Long> ids = folderService.descendantIds(user.getId(), folderId);
        for (Long id : ids) {
            for (FileRecord f : files.findByFolder(id)) {
                destroyFile(f);
            }
        }
        for (Long id : ids) {
            folders.deleteRow(id);
        }
    }

    // șterge definitiv: fișierele criptate de pe disc + toate metadatele asociate
    private void destroyFile(FileRecord f) {
        Set<String> storedNames = new LinkedHashSet<>();
        storedNames.add(f.getStoredFilename());
        for (FileVersion v : versions.findByFile(f.getId())) {
            storedNames.add(v.storedFilename());
        }
        for (String name : storedNames) {
            storage.delete(name);
        }
        shares.deleteByFile(f.getId());
        links.deleteByFile(f.getId());
        comments.deleteByFile(f.getId());
        versions.deleteByFile(f.getId());
        files.deleteRow(f.getId());
    }

    public List<FileRecord> listTrashFiles(User user) {
        return files.findTrashByOwner(user.getId());
    }

    public List<Folder> listTrashFolders(User user) {
        return folderService.listTrash(user);
    }

    // ===================== căutare (nume + conținut text) =====================

    public List<Map<String, Object>> search(User user, String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim().toLowerCase();
        if (q.length() < 2) {
            throw new InvalidInputException("Introdu cel puțin 2 caractere");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        int contentScans = 0;
        for (FileRecord f : listVisible(user)) {
            if (out.size() >= 50) break;
            String match = null;
            if (f.getOriginalFilename().toLowerCase().contains(q)) {
                match = "name";
            } else if (FileTypeValidator.isTextLike(f.getContentType())
                    && f.getFileSize() <= SEARCH_MAX_CONTENT_BYTES && contentScans < SEARCH_MAX_CONTENT_SCANS) {
                contentScans++;
                try {
                    String text = new String(readCurrent(f), StandardCharsets.UTF_8).toLowerCase();
                    if (text.contains(q)) match = "content";
                } catch (RuntimeException e) {
                    // fișier ilizibil: îl sărim
                }
            }
            if (match != null) {
                out.add(Http.obj("id", f.getId(), "originalFilename", f.getOriginalFilename(),
                        "fileSize", f.getFileSize(), "contentType", f.getContentType(),
                        "uploadedAt", f.getUploadedAt().toString(), "folderId", f.getFolderId(), "match", match));
            }
        }
        return out;
    }
}
