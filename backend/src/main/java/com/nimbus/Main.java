package com.nimbus;

import com.nimbus.config.AppConfig;
import com.nimbus.config.GsonJsonMapper;
import com.nimbus.controller.AccountController;
import com.nimbus.controller.AuthController;
import com.nimbus.controller.FileController;
import com.nimbus.controller.ShareController;
import com.nimbus.repository.*;
import com.nimbus.service.*;
import com.nimbus.util.Http;
import io.javalin.Javalin;
import io.javalin.http.HttpResponseException;
import io.javalin.http.HttpStatus;
import io.javalin.http.staticfiles.Location;

import java.net.URI;
import java.time.Duration;

public class Main {

    public static void main(String[] args) {
        Database.initSchema();

        // ----- repository -----
        UserRepository userRepository = new UserRepository();
        SessionRepository sessionRepository = new SessionRepository();
        FileRepository fileRepository = new FileRepository();
        FolderRepository folderRepository = new FolderRepository();
        VersionRepository versionRepository = new VersionRepository();
        ShareRepository shareRepository = new ShareRepository();
        ShareLinkRepository shareLinkRepository = new ShareLinkRepository();
        CommentRepository commentRepository = new CommentRepository();
        NotificationRepository notificationRepository = new NotificationRepository();
        DeviceRepository deviceRepository = new DeviceRepository();

        // ----- servicii (dependințe injectate prin constructor, programare pe interfețe) -----
        SecurityLogger securityLog = new SecurityLogger(Database.DATA_DIR + "/security.log");
        PasswordPolicy passwordPolicy = new PasswordPolicy();
        AuthService authService = new BCryptAuthService(userRepository, passwordPolicy);
        SessionService sessionService = new SessionService(sessionRepository, userRepository);
        EncryptionService encryptionService = new AesEncryptionService();
        FileStorageService fileStorageService = new LocalFileStorageService();
        TwoFactorService twoFactorService = new TwoFactorService(new TotpService(), encryptionService, userRepository);
        LoginRateLimiter userLimiter = new LoginRateLimiter(5, Duration.ofMinutes(15), Duration.ofMinutes(15));
        LoginRateLimiter ipLimiter = new LoginRateLimiter(30, Duration.ofMinutes(15), Duration.ofMinutes(15));
        LoginRateLimiter linkLimiter = new LoginRateLimiter(10, Duration.ofMinutes(15), Duration.ofMinutes(15));
        FolderService folderService = new FolderService(folderRepository);
        FileService fileService = new FileService(fileRepository, versionRepository, folderRepository, folderService,
                shareRepository, shareLinkRepository, commentRepository, notificationRepository, userRepository,
                encryptionService, fileStorageService, new FileTypeValidator(), securityLog);
        ShareService shareService = new ShareService(fileService, shareRepository, shareLinkRepository,
                userRepository, notificationRepository, securityLog, linkLimiter);
        StatsService statsService = new StatsService(fileService, folderService, shareRepository);
        DeviceService deviceService = new DeviceService(deviceRepository, notificationRepository, securityLog);

        // CORS doar dacă FRONTEND_ORIGIN e setat explicit (frontend pe alt origin, în dev); în producție same-origin
        String frontendOrigin = System.getenv("FRONTEND_ORIGIN");
        boolean corsEnabled = frontendOrigin != null && !frontendOrigin.isBlank();

        Javalin app = Javalin.create(config -> {
            config.jsonMapper(new GsonJsonMapper());
            // plasă de siguranță pentru body-uri mari (+ overhead multipart)
            config.http.maxRequestSize = AppConfig.MAX_UPLOAD_BYTES + 1024 * 1024;
            // build-ul React servit de același backend (același origin => cookie SameSite=Strict funcționează)
            config.staticFiles.add(sf -> {
                sf.hostedPath = "/";
                sf.directory = "public";
                sf.location = Location.EXTERNAL;
                // altfel manifestul PWA e servit fără Content-Type (alertă ZAP 10019)
                sf.mimeTypes.add("application/manifest+json", "webmanifest");
            });
            config.spaRoot.addFile("/", "public/index.html", Location.EXTERNAL);
        });

        // ----- header-e de securitate + protecție CSRF (verificare Origin) -----
        app.before(ctx -> {
            ctx.header("X-Content-Type-Options", "nosniff");
            ctx.header("X-Frame-Options", "SAMEORIGIN");
            ctx.header("Referrer-Policy", "no-referrer");
            ctx.header("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
            if (!ctx.path().startsWith("/api/")) {
                ctx.header("Content-Security-Policy",
                        "default-src 'self'; img-src 'self' data: blob:; style-src 'self'; "
                                + "script-src 'self'; frame-src 'self'; object-src 'self'; frame-ancestors 'self'; "
                                + "base-uri 'self'; form-action 'self'");
            } else {
                // răspunsurile API sunt JSON: nu au voie să încarce nimic și nu pot fi încadrate (alertă ZAP 10038)
                ctx.header("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
            }
            if (AppConfig.COOKIE_SECURE) {
                ctx.header("Strict-Transport-Security", "max-age=31536000");
            }
            if (corsEnabled) {
                ctx.header("Access-Control-Allow-Origin", frontendOrigin);
                ctx.header("Access-Control-Allow-Credentials", "true");
                ctx.header("Access-Control-Allow-Methods", "GET, POST, DELETE, PUT, OPTIONS");
                ctx.header("Access-Control-Allow-Headers", "Content-Type");
            }

            // CSRF: cererile care modifică starea trebuie să vină de pe același origin (pe lângă SameSite=Strict)
            String method = ctx.method().name();
            boolean stateChanging = !(method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS"));
            String origin = ctx.header("Origin");
            if (stateChanging && ctx.path().startsWith("/api/") && origin != null && !origin.equals("null")) {
                String originAuthority;
                try {
                    originAuthority = URI.create(origin).getRawAuthority();
                } catch (IllegalArgumentException e) {
                    originAuthority = null;
                }
                String host = ctx.header("Host");
                boolean sameOrigin = originAuthority != null && originAuthority.equalsIgnoreCase(host);
                boolean allowedDev = corsEnabled && origin.equals(frontendOrigin);
                if (!sameOrigin && !allowedDev) {
                    securityLog.log("CSRF_BLOCKED", null, Http.clientIp(ctx), "origin=" + origin + " path=" + ctx.path());
                    throw new ApiException(403, "Origine nepermisă");
                }
            }
        });

        // erori centralizate -> {"error": "..."}; erorile neprevăzute nu expun detalii interne
        app.exception(ApiException.class, (e, ctx) -> ctx.status(e.getStatus()).json(Http.obj("error", e.getMessage())));
        // excepțiile proprii Javalin (ex. 413 corp prea mare) își păstrează statusul
        app.exception(HttpResponseException.class, (e, ctx) -> ctx.status(e.getStatus()).json(Http.obj("error", e.getMessage())));
        app.exception(Exception.class, (e, ctx) -> {
            // multipart malformat (ex. newline în filename, găsit de ZAP) = eroare a clientului, nu 500
            if (e instanceof IllegalStateException && e.getCause() != null
                    && e.getCause().getClass().getName().contains("MultiPart")) {
                ctx.status(HttpStatus.BAD_REQUEST).json(Http.obj("error", "Cerere multipart invalidă"));
                return;
            }
            System.err.println("Eroare neprevăzută pe " + ctx.path() + ": " + e);
            e.printStackTrace();
            ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).json(Http.obj("error", "Eroare internă de server"));
        });

        app.options("/*", ctx -> ctx.status(HttpStatus.OK));
        app.get("/health", ctx -> ctx.result("Nimbus server is running"));

        new AuthController(authService, sessionService, twoFactorService, new LoginChallengeService(),
                userLimiter, ipLimiter, deviceService, fileService, securityLog).register(app);
        new FileController(sessionService, fileService, folderService, commentRepository,
                notificationRepository, securityLog).register(app);
        new ShareController(sessionService, shareService, fileService).register(app);
        new AccountController(sessionService, notificationRepository, statsService).register(app);

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "7070"));
        app.start(port);
        System.out.println("Nimbus pornit pe portul " + port + " (parole compromise încărcate: "
                + passwordPolicy.breachedListSize() + ")");
    }
}
