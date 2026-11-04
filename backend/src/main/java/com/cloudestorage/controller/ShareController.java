package com.cloudestorage.controller;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.dto.Requests;
import com.cloudestorage.model.FileRecord;
import com.cloudestorage.model.Share;
import com.cloudestorage.model.ShareLink;
import com.cloudestorage.model.ShareLink.PermissionType;
import com.cloudestorage.model.User;
import com.cloudestorage.service.ApiException;
import com.cloudestorage.service.FileService;
import com.cloudestorage.service.SessionService;
import com.cloudestorage.service.ShareService;
import com.cloudestorage.util.Http;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;

import java.util.Map;

// partajare către utilizatori, link-uri publice (creare/gestionare) și accesul public prin link
public class ShareController {

    private final SessionService sessionService;
    private final ShareService shareService;
    private final FileService fileService;

    public ShareController(SessionService sessionService, ShareService shareService, FileService fileService) {
        this.sessionService = sessionService;
        this.shareService = shareService;
        this.fileService = fileService;
    }

    public void register(Javalin app) {
        // ----- partajare către utilizatori -----
        app.post("/api/shares", this::createShare);
        app.get("/api/shares/by-me", ctx -> ctx.json(shareService.listSharedByMe(Http.requireUser(ctx, sessionService))));
        app.get("/api/shares/with-me", ctx -> ctx.json(shareService.listSharedWithMe(Http.requireUser(ctx, sessionService))));
        app.delete("/api/shares/{id}", this::revokeShare);
        // ----- link-uri -----
        app.post("/api/files/{id}/links", this::createLink);
        app.get("/api/links", ctx -> ctx.json(shareService.listLinks(Http.requireUser(ctx, sessionService))));
        app.delete("/api/links/{id}", this::revokeLink);
        // ----- acces public (fără cont) -----
        app.get("/api/public/links/{token}", this::linkInfo);
        app.get("/api/public/links/{token}/download", this::linkDownloadGet);
        app.post("/api/public/links/{token}/download", this::linkDownloadPost);
        app.post("/api/public/links/{token}/upload", this::linkUpload);
    }

    private void createShare(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.Share req = Http.body(ctx, Requests.Share.class);
        if (req.fileId == null) throw new ApiException(400, "fileId lipsă");
        Share s = shareService.shareWithUser(user, req.fileId, req.username,
                ShareService.parsePermission(req.permission), Http.clientIp(ctx));
        ctx.status(HttpStatus.CREATED).json(Http.obj("id", s.id(), "fileId", s.fileId(), "permission", s.permission().name()));
    }

    private void revokeShare(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        shareService.revokeShare(user, Http.id(ctx.pathParam("id")), Http.clientIp(ctx));
        ctx.json(Http.obj("message", "Acces retras"));
    }

    private void createLink(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.CreateLink req = Http.body(ctx, Requests.CreateLink.class);
        ShareLink l = shareService.createLink(user, Http.id(ctx.pathParam("id")), req.expiresInHours,
                req.password, ShareService.parsePermission(req.permission), Http.clientIp(ctx));
        ctx.status(HttpStatus.CREATED).json(Http.obj(
                "id", l.getId(), "token", l.getToken(), "permission", l.getPermission().name(),
                "expiresAt", l.getExpiresAt().toString(), "passwordProtected", l.getPasswordHash() != null));
    }

    private void revokeLink(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        shareService.revokeLink(user, Http.id(ctx.pathParam("id")), Http.clientIp(ctx));
        ctx.json(Http.obj("message", "Link revocat"));
    }

    // ----- acces public -----

    private void linkInfo(Context ctx) {
        ShareLink l = shareService.requireUsableLink(ctx.pathParam("token"));
        FileRecord f = shareService.linkedFile(l);
        ctx.json(Http.obj("name", f.getOriginalFilename(), "size", f.getFileSize(), "contentType", f.getContentType(),
                "permission", l.getPermission().name(), "passwordRequired", l.getPasswordHash() != null,
                "expiresAt", l.getExpiresAt() == null ? null : l.getExpiresAt().toString()));
    }

    // GET: doar pentru link-uri fără parolă (parola nu se trimite niciodată în URL)
    private void linkDownloadGet(Context ctx) {
        ShareLink l = shareService.requireUsableLink(ctx.pathParam("token"));
        if (l.getPasswordHash() != null) {
            throw new ApiException(401, "Link protejat cu parolă");
        }
        sendLinkFile(ctx, l);
    }

    private void linkDownloadPost(Context ctx) {
        ShareLink l = shareService.requireUsableLink(ctx.pathParam("token"));
        Requests.LinkPassword req = Http.body(ctx, Requests.LinkPassword.class);
        shareService.checkLinkPassword(l, req.password, Http.clientIp(ctx));
        sendLinkFile(ctx, l);
    }

    private void sendLinkFile(Context ctx, ShareLink l) {
        FileRecord f = shareService.linkedFile(l);
        byte[] data = fileService.readCurrent(f);
        shareService.recordLinkDownload(l, Http.clientIp(ctx));
        Http.sendFile(ctx, f.getOriginalFilename(), f.getContentType(), data, false);
    }

    // WRITE: oricine are link-ul (și parola) poate încărca o versiune nouă a fișierului
    private void linkUpload(Context ctx) throws Exception {
        ShareLink l = shareService.requireUsableLink(ctx.pathParam("token"));
        if (l.getPermission() != PermissionType.WRITE) {
            throw new ApiException(403, "Acest link permite doar citirea");
        }
        String ip = Http.clientIp(ctx);
        shareService.checkLinkPassword(l, ctx.formParam("password"), ip);
        byte[] data = Http.readUpload(ctx.uploadedFile("file"), AppConfig.MAX_UPLOAD_BYTES);
        FileRecord f = shareService.linkedFile(l);
        var v = fileService.addVersion(f, data, "un vizitator (link public)", null, ip);
        ctx.status(HttpStatus.CREATED).json(Http.obj("version", v.versionNo()));
    }
}
