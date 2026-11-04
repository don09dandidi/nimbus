package com.cloudestorage.controller;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.dto.ChangePasswordRequest;
import com.cloudestorage.dto.LoginRequest;
import com.cloudestorage.dto.RegisterRequest;
import com.cloudestorage.dto.Requests;
import com.cloudestorage.model.Session;
import com.cloudestorage.model.User;
import com.cloudestorage.service.ApiException;
import com.cloudestorage.service.AuthService;
import com.cloudestorage.service.DeviceService;
import com.cloudestorage.service.FileService;
import com.cloudestorage.service.LoginChallengeService;
import com.cloudestorage.service.LoginRateLimiter;
import com.cloudestorage.service.SecurityLogger;
import com.cloudestorage.service.SessionService;
import com.cloudestorage.service.TwoFactorService;
import com.cloudestorage.util.Http;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// cont: înregistrare, login (+2FA), logout, sesiuni active, schimbare parolă, configurare 2FA
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;
    private final TwoFactorService twoFactorService;
    private final LoginChallengeService challenges;
    private final LoginRateLimiter userLimiter;
    private final LoginRateLimiter ipLimiter;
    private final DeviceService deviceService;
    private final FileService fileService;
    private final SecurityLogger securityLog;

    public AuthController(AuthService authService, SessionService sessionService, TwoFactorService twoFactorService,
                          LoginChallengeService challenges, LoginRateLimiter userLimiter, LoginRateLimiter ipLimiter,
                          DeviceService deviceService, FileService fileService, SecurityLogger securityLog) {
        this.authService = authService;
        this.sessionService = sessionService;
        this.twoFactorService = twoFactorService;
        this.challenges = challenges;
        this.userLimiter = userLimiter;
        this.ipLimiter = ipLimiter;
        this.deviceService = deviceService;
        this.fileService = fileService;
        this.securityLog = securityLog;
    }

    public void register(Javalin app) {
        app.post("/api/register", this::register);
        app.post("/api/login", this::login);
        app.post("/api/login/2fa", this::loginTwoFactor);
        app.post("/api/logout", this::logout);
        app.post("/api/logout-all", this::logoutAll);
        app.get("/api/me", this::me);
        app.post("/api/change-password", this::changePassword);
        app.get("/api/sessions", this::listSessions);
        app.delete("/api/sessions/{id}", this::revokeSession);
        app.post("/api/2fa/setup", this::twoFactorSetup);
        app.post("/api/2fa/enable", this::twoFactorEnable);
        app.post("/api/2fa/disable", this::twoFactorDisable);
    }

    private void register(Context ctx) {
        RegisterRequest req = Http.body(ctx, RegisterRequest.class);
        String ip = Http.clientIp(ctx);
        // limitare și pe înregistrări (anti-abuz): același contor de IP
        long locked = ipLimiter.secondsLocked("ip:" + ip);
        if (locked > 0) throw tooMany(ctx, locked);

        User user = authService.register(req.username, req.password);
        securityLog.log("REGISTER", user.getId(), ip, "username=" + user.getUsername());
        ctx.status(HttpStatus.CREATED).json(Http.obj(
                "id", user.getId(), "username", user.getUsername(), "createdAt", user.getCreatedAt().toString()));
    }

    private void login(Context ctx) {
        LoginRequest req = Http.body(ctx, LoginRequest.class);
        String ip = Http.clientIp(ctx);
        String userKey = "u:" + (req.username == null ? "" : req.username.toLowerCase());
        String ipKey = "ip:" + ip;

        long locked = Math.max(userLimiter.secondsLocked(userKey), ipLimiter.secondsLocked(ipKey));
        if (locked > 0) {
            securityLog.log("LOGIN_LOCKED", null, ip, "username=" + req.username);
            throw tooMany(ctx, locked);
        }

        User user;
        try {
            user = authService.login(req.username, req.password);
        } catch (ApiException e) {
            userLimiter.recordFailure(userKey);
            ipLimiter.recordFailure(ipKey);
            securityLog.log("LOGIN_FAILURE", null, ip, "username=" + req.username);
            throw e;
        }
        userLimiter.recordSuccess(userKey);

        if (user.isTwoFactorEnabled()) {
            String challenge = challenges.create(user.getId());
            ctx.status(HttpStatus.OK).json(Http.obj("twoFactorRequired", true, "challenge", challenge));
            return;
        }
        completeLogin(ctx, user, ip);
    }

    private void loginTwoFactor(Context ctx) {
        Requests.TwoFactorLogin req = Http.body(ctx, Requests.TwoFactorLogin.class);
        String ip = Http.clientIp(ctx);
        long locked = ipLimiter.secondsLocked("ip:" + ip);
        if (locked > 0) throw tooMany(ctx, locked);

        LoginChallengeService.Challenge ch = challenges.get(req.challenge);
        if (ch == null) {
            throw new ApiException(401, "Verificarea a expirat. Autentifică-te din nou.");
        }
        User user = authServiceUser(ch.userId);
        if (user == null || !twoFactorService.verify(user, req.code)) {
            challenges.recordFailure(req.challenge);
            ipLimiter.recordFailure("ip:" + ip);
            securityLog.log("2FA_FAILURE", ch.userId, ip, "login");
            throw new ApiException(401, "Cod incorect");
        }
        challenges.remove(req.challenge);
        completeLogin(ctx, user, ip);
    }

    private User authServiceUser(long id) {
        return sessionService.userById(id);
    }

    private void completeLogin(Context ctx, User user, String ip) {
        String ua = ctx.userAgent();
        Session session = sessionService.createSession(user, ip, ua);
        setSessionCookie(ctx, session.getToken());
        deviceService.onLogin(user, ip, ua);
        securityLog.log("LOGIN_SUCCESS", user.getId(), ip, "2fa=" + user.isTwoFactorEnabled());
        ctx.status(HttpStatus.OK).json(Http.obj(
                "id", user.getId(), "username", user.getUsername(), "createdAt", user.getCreatedAt().toString()));
    }

    private void logout(Context ctx) {
        String token = ctx.cookie(Http.SESSION_COOKIE);
        User user = sessionService.validate(token);
        // revocăm tokenul în DB, nu doar ștergem cookie-ul — altfel rămâne valid până la expirare (24h)
        sessionService.revoke(token);
        ctx.removeCookie(Http.SESSION_COOKIE, "/");
        if (user != null) securityLog.log("LOGOUT", user.getId(), Http.clientIp(ctx), "");
        ctx.status(HttpStatus.OK).json(Http.obj("message", "Deconectat"));
    }

    private void logoutAll(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        sessionService.revokeAllForUser(user.getId());
        ctx.removeCookie(Http.SESSION_COOKIE, "/");
        securityLog.log("LOGOUT_ALL", user.getId(), Http.clientIp(ctx), "");
        ctx.status(HttpStatus.OK).json(Http.obj("message", "Toate sesiunile au fost revocate"));
    }

    private void me(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        ctx.json(Http.obj(
                "id", user.getId(), "username", user.getUsername(),
                "createdAt", user.getCreatedAt().toString(),
                "twoFactorEnabled", user.isTwoFactorEnabled(),
                "storageUsed", fileService.storageUsed(user.getId()),
                "storageLimit", AppConfig.STORAGE_LIMIT_BYTES));
    }

    private void changePassword(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        ChangePasswordRequest req = Http.body(ctx, ChangePasswordRequest.class);
        String ip = Http.clientIp(ctx);

        String key = "pw:" + user.getId();
        long locked = userLimiter.secondsLocked(key);
        if (locked > 0) throw tooMany(ctx, locked);

        if (req.currentPassword == null || !user.checkPassword(req.currentPassword)) {
            userLimiter.recordFailure(key);
            securityLog.log("PASSWORD_CHANGE_FAILED", user.getId(), ip, "parola curentă greșită");
            throw new ApiException(403, "Parola curentă este incorectă");
        }
        userLimiter.recordSuccess(key);
        authService.changePassword(user, req.newPassword); // aplică politica de parole
        // după schimbarea parolei, toate celelalte sesiuni sunt revocate
        sessionService.revokeAllExcept(user.getId(), ctx.cookie(Http.SESSION_COOKIE));
        securityLog.log("PASSWORD_CHANGED", user.getId(), ip, "");
        ctx.json(Http.obj("message", "Parola a fost actualizată. Celelalte sesiuni au fost deconectate."));
    }

    private void listSessions(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        String current = ctx.cookie(Http.SESSION_COOKIE);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Session s : sessionService.listActive(user.getId())) {
            out.add(Http.obj("id", s.getId(), "createdAt", s.getCreatedAt().toString(),
                    "expiresAt", s.getExpiresAt().toString(), "ip", s.getIp(), "userAgent", s.getUserAgent(),
                    "current", s.getToken().equals(current)));
        }
        ctx.json(out);
    }

    private void revokeSession(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        long id = Http.id(ctx.pathParam("id"));
        if (!sessionService.revokeById(user.getId(), id)) {
            throw new ApiException(404, "Sesiune inexistentă");
        }
        securityLog.log("SESSION_REVOKED", user.getId(), Http.clientIp(ctx), "sessionId=" + id);
        ctx.json(Http.obj("message", "Sesiune revocată"));
    }

    private void twoFactorSetup(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        TwoFactorService.Setup setup = twoFactorService.beginSetup(user);
        ctx.json(Http.obj("secret", setup.secret(), "otpauthUri", setup.otpauthUri()));
    }

    private void twoFactorEnable(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.Code req = Http.body(ctx, Requests.Code.class);
        twoFactorService.confirmSetup(user, req.code);
        securityLog.log("2FA_ENABLED", user.getId(), Http.clientIp(ctx), "");
        ctx.json(Http.obj("message", "Autentificarea cu doi factori este activă"));
    }

    private void twoFactorDisable(Context ctx) {
        User user = Http.requireUser(ctx, sessionService);
        Requests.DisableTwoFactor req = Http.body(ctx, Requests.DisableTwoFactor.class);
        String ip = Http.clientIp(ctx);
        if (!user.isTwoFactorEnabled()) {
            throw new ApiException(409, "2FA nu este activ");
        }
        if (req.password == null || !user.checkPassword(req.password) || !twoFactorService.verify(user, req.code)) {
            securityLog.log("2FA_DISABLE_FAILED", user.getId(), ip, "");
            throw new ApiException(403, "Parola sau codul sunt incorecte");
        }
        twoFactorService.disable(user);
        securityLog.log("2FA_DISABLED", user.getId(), ip, "");
        ctx.json(Http.obj("message", "2FA a fost dezactivat"));
    }

    private ApiException tooMany(Context ctx, long seconds) {
        ctx.header("Retry-After", String.valueOf(seconds));
        return new ApiException(429, "Prea multe încercări. Încearcă din nou peste " + (seconds / 60 + 1) + " minute.");
    }

    private static void setSessionCookie(Context ctx, String token) {
        StringBuilder cookie = new StringBuilder();
        cookie.append(Http.SESSION_COOKIE).append("=").append(token)
              .append("; Path=/")
              .append("; HttpOnly")
              .append("; SameSite=Strict")
              .append("; Max-Age=").append(60 * AppConfig.SESSION_HOURS * 60);
        if (AppConfig.COOKIE_SECURE) {
            cookie.append("; Secure");
        }
        ctx.header("Set-Cookie", cookie.toString());
    }
}
