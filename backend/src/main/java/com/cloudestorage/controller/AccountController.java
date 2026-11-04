package com.cloudestorage.controller;

import com.cloudestorage.model.Notification;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.NotificationRepository;
import com.cloudestorage.service.SessionService;
import com.cloudestorage.service.StatsService;
import com.cloudestorage.util.Http;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// notificări și statistici (dashboard)
public class AccountController {

    private final SessionService sessionService;
    private final NotificationRepository notifications;
    private final StatsService statsService;

    public AccountController(SessionService sessionService, NotificationRepository notifications, StatsService statsService) {
        this.sessionService = sessionService;
        this.notifications = notifications;
        this.statsService = statsService;
    }

    public void register(Javalin app) {
        app.get("/api/notifications", this::list);
        app.post("/api/notifications/read-all", this::readAll);
        app.post("/api/notifications/{id}/read", this::readOne);
        app.get("/api/stats", ctx -> ctx.json(statsService.stats(Http.requireUser(ctx, sessionService))));
    }

    private void list(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Notification n : notifications.findByUser(user.getId(), 100)) {
            out.add(Http.obj("id", n.id(), "type", n.type(), "text", n.text(),
                    "createdAt", n.createdAt().toString(), "read", n.read()));
        }
        ctx.json(out);
    }

    private void readAll(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        notifications.markAllRead(user.getId());
        ctx.json(Http.obj("message", "ok"));
    }

    private void readOne(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        notifications.markRead(user.getId(), Http.id(ctx.pathParam("id")));
        ctx.json(Http.obj("message", "ok"));
    }
}
