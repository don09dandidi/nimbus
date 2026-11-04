package com.cloudestorage.controller;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.dto.Requests;
import com.cloudestorage.model.Comment;
import com.cloudestorage.model.FileRecord;
import com.cloudestorage.model.FileVersion;
import com.cloudestorage.model.Folder;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.CommentRepository;
import com.cloudestorage.repository.NotificationRepository;
import com.cloudestorage.service.ApiException;
import com.cloudestorage.service.FileService;
import com.cloudestorage.service.FileService.Access;
import com.cloudestorage.service.FolderService;
import com.cloudestorage.service.InvalidInputException;
import com.cloudestorage.service.SecurityLogger;
import com.cloudestorage.service.SessionService;
import com.cloudestorage.util.Http;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// fișiere, foldere, coș, versiuni, comentarii, căutare
public class FileController {

    private final SessionService sessionService;
    private final FileService fileService;
    private final FolderService folderService;
    private final CommentRepository comments;
    private final NotificationRepository notifications;
    private final SecurityLogger securityLog;

    public FileController(SessionService sessionService, FileService fileService, FolderService folderService,
                          CommentRepository comments, NotificationRepository notifications, SecurityLogger securityLog) {
        this.sessionService = sessionService;
        this.fileService = fileService;
        this.folderService = folderService;
        this.comments = comments;
        this.notifications = notifications;
        this.securityLog = securityLog;
    }

    public static Map<String, Object> fileJson(FileRecord f) {
        return Http.obj(
                "id", f.getId(),
                "originalFilename", f.getOriginalFilename(),
                "fileSize", f.getFileSize(),
                "contentType", f.getContentType() == null ? "" : f.getContentType(),
                "uploadedAt", f.getUploadedAt().toString(),
                "deletedAt", f.getDeletedAt() == null ? null : f.getDeletedAt().toString(),
                "folderId", f.getFolderId());
    }

    public static Map<String, Object> folderJson(Folder f) {
        return Http.obj(
                "id", f.id(), "name", f.name(), "parentId", f.parentId(),
                "createdAt", f.createdAt().toString(),
                "deletedAt", f.deletedAt() == null ? null : f.deletedAt().toString());
    }

    public void register(Javalin app) {
        // ----- fișiere -----
        app.post("/api/files", this::upload);
        app.get("/api/files", this::list);
        app.get("/api/files/{id}", this::download);
        app.delete("/api/files/{id}", this::trash);
        app.put("/api/files/{id}/move", this::move);
        app.put("/api/files/{id}/rename", this::rename);
        app.post("/api/files/{id}/restore", this::restore);
        app.delete("/api/files/{id}/permanent", this::permanentDelete);
        // ----- versiuni -----
        app.get("/api/files/{id}/versions", this::listVersions);
        app.post("/api/files/{id}/versions", this::uploadVersion);
        app.get("/api/files/{id}/versions/{n}", this::downloadVersion);
        app.post("/api/files/{id}/versions/{n}/restore", this::restoreVersion);
        // ----- comentarii -----
        app.get("/api/files/{id}/comments", this::listComments);
        app.post("/api/files/{id}/comments", this::addComment);
        // ----- coș + căutare -----
        app.get("/api/trash", this::trashList);
        app.get("/api/search", this::search);
        // ----- foldere -----
        app.get("/api/folders", this::listFolders);
        app.post("/api/folders", this::createFolder);
        app.put("/api/folders/{id}/rename", this::renameFolder);
        app.delete("/api/folders/{id}", this::trashFolder);
        app.post("/api/folders/{id}/restore", this::restoreFolder);
        app.delete("/api/folders/{id}/permanent", this::permanentDeleteFolder);
    }

    private void upload(Context ctx) throws Exception {
        User user = Http.requireUser(ctx, sessionService);
        byte[] data = Http.readUpload(ctx.uploadedFile("file"), AppConfig.MAX_UPLOAD_BYTES);
        Long folderId = Http.optionalId(ctx.formParam("folderId"));
        FileRecord saved = fileService.upload(user, ctx.uploadedFile("file").filename(), data, folderId, Http.clientIp(ctx));
        ctx.status(HttpStatus.CREATED).json(fileJson(saved));
    }

    private void list(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        List<Map<String, Object>> out = new ArrayList<>();
        for (FileRecord f : fileService.listVisible(user)) out.add(fileJson(f));
        ctx.json(out);
    }

    private void download(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.READ);
        boolean inline = "1".equals(ctx.queryParam("inline"));
        byte[] data = fileService.readCurrent(f);
        securityLog.log("FILE_DOWNLOAD", user.getId(), Http.clientIp(ctx), "fileId=" + f.getId() + (inline ? " inline" : ""));
        Http.sendFile(ctx, f.getOriginalFilename(), f.getContentType(), data, inline);
    }

    private void trash(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        long id = Http.id(ctx.pathParam("id"));
        fileService.trashFile(user, id);
        securityLog.log("FILE_TRASHED", user.getId(), Http.clientIp(ctx), "fileId=" + id);
        ctx.json(Http.obj("message", "Fișier mutat în coș"));
    }

    private void move(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.Move req = Http.body(ctx, Requests.Move.class);
        fileService.move(user, Http.id(ctx.pathParam("id")), req.folderId);
        ctx.json(Http.obj("message", "Fișier mutat"));
    }

    private void rename(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.Rename req = Http.body(ctx, Requests.Rename.class);
        fileService.rename(user, Http.id(ctx.pathParam("id")), req.name);
        ctx.json(Http.obj("message", "Fișier redenumit"));
    }

    private void restore(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        fileService.restoreFile(user, Http.id(ctx.pathParam("id")));
        ctx.json(Http.obj("message", "Fișier restaurat"));
    }

    private void permanentDelete(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        long id = Http.id(ctx.pathParam("id"));
        fileService.permanentDeleteFile(user, id);
        securityLog.log("FILE_DELETED_PERMANENTLY", user.getId(), Http.clientIp(ctx), "fileId=" + id);
        ctx.json(Http.obj("message", "Fișier șters definitiv"));
    }

    // ===================== versiuni =====================

    private void listVersions(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.READ);
        List<FileVersion> versions = fileService.listVersions(f);
        int max = versions.isEmpty() ? 0 : versions.get(0).versionNo();
        List<Map<String, Object>> out = new ArrayList<>();
        for (FileVersion v : versions) {
            out.add(Http.obj("version", v.versionNo(), "size", v.fileSize(), "contentType", v.contentType(),
                    "createdAt", v.createdAt().toString(), "createdBy", v.createdBy(), "current", v.versionNo() == max));
        }
        ctx.json(out);
    }

    private void uploadVersion(Context ctx) throws Exception {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.WRITE);
        byte[] data = Http.readUpload(ctx.uploadedFile("file"), AppConfig.MAX_UPLOAD_BYTES);
        FileVersion v = fileService.addVersion(f, data, user.getUsername(), user, Http.clientIp(ctx));
        ctx.status(HttpStatus.CREATED).json(Http.obj("version", v.versionNo()));
    }

    private void downloadVersion(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.READ);
        FileVersion v = fileService.getVersion(f, (int) Http.id(ctx.pathParam("n")));
        Http.sendFile(ctx, f.getOriginalFilename(), v.contentType(), fileService.readVersion(v), false);
    }

    private void restoreVersion(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.OWNER);
        FileVersion v = fileService.restoreVersion(user, f, (int) Http.id(ctx.pathParam("n")));
        ctx.json(Http.obj("version", v.versionNo()));
    }

    // ===================== comentarii =====================

    private void listComments(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.READ);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Comment c : comments.findByFile(f.getId())) {
            out.add(Http.obj("id", c.id(), "user", c.username(), "text", c.text(), "createdAt", c.createdAt().toString()));
        }
        ctx.json(out);
    }

    private void addComment(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        FileRecord f = fileService.requireAccess(user, Http.id(ctx.pathParam("id")), Access.READ);
        Requests.Comment req = Http.body(ctx, Requests.Comment.class);
        String text = req.text == null ? "" : req.text.replaceAll("[\\p{Cntrl}&&[^\\n]]", "").trim();
        if (text.isEmpty() || text.length() > 2000) {
            throw new InvalidInputException("Comentariul trebuie să aibă între 1 și 2000 de caractere");
        }
        Comment c = comments.save(f.getId(), user.getId(), user.getUsername(), text);
        if (f.getOwnerId() != user.getId()) {
            notifications.create(f.getOwnerId(), "message",
                    user.getUsername() + " a comentat la „" + f.getOriginalFilename() + "”");
        }
        ctx.status(HttpStatus.CREATED).json(Http.obj(
                "id", c.id(), "user", c.username(), "text", c.text(), "createdAt", c.createdAt().toString()));
    }

    // ===================== coș + căutare =====================

    private void trashList(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        List<Map<String, Object>> files = new ArrayList<>();
        for (FileRecord f : fileService.listTrashFiles(user)) files.add(fileJson(f));
        List<Map<String, Object>> folders = new ArrayList<>();
        for (Folder f : fileService.listTrashFolders(user)) folders.add(folderJson(f));
        ctx.json(Http.obj("files", files, "folders", folders));
    }

    private void search(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        ctx.json(fileService.search(user, ctx.queryParam("q")));
    }

    // ===================== foldere =====================

    private void listFolders(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Folder f : folderService.listVisible(user)) out.add(folderJson(f));
        ctx.json(out);
    }

    private void createFolder(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.CreateFolder req = Http.body(ctx, Requests.CreateFolder.class);
        Folder f = folderService.create(user, req.name, req.parentId);
        ctx.status(HttpStatus.CREATED).json(folderJson(f));
    }

    private void renameFolder(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.Rename req = Http.body(ctx, Requests.Rename.class);
        folderService.rename(user, Http.id(ctx.pathParam("id")), req.name);
        ctx.json(Http.obj("message", "Folder redenumit"));
    }

    private void trashFolder(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        folderService.trash(user, Http.id(ctx.pathParam("id")));
        ctx.json(Http.obj("message", "Folder mutat în coș"));
    }

    private void restoreFolder(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        folderService.restore(user, Http.id(ctx.pathParam("id")));
        ctx.json(Http.obj("message", "Folder restaurat"));
    }

    private void permanentDeleteFolder(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        long id = Http.id(ctx.pathParam("id"));
        fileService.permanentDeleteFolder(user, id);
        securityLog.log("FOLDER_DELETED_PERMANENTLY", user.getId(), Http.clientIp(ctx), "folderId=" + id);
        ctx.json(Http.obj("message", "Folder șters definitiv"));
    }
}
