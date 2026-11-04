package com.cloudestorage.util;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.model.User;
import com.cloudestorage.service.ApiException;
import com.cloudestorage.service.SessionService;
import io.javalin.http.Context;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Http {

    public static final String SESSION_COOKIE = "session";

    private Http() {}

    // JSON: Map.of nu acceptă null; aici valorile null sunt permise
    public static Map<String, Object> obj(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            m.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return m;
    }

    public static User requireUser(Context ctx, SessionService sessionService) {
        User user = sessionService.validate(ctx.cookie(SESSION_COOKIE));
        if (user == null) {
            throw new ApiException(401, "Neautentificat");
        }
        return user;
    }

    public static <T> T body(Context ctx, Class<T> type) {
        T value;
        try {
            value = ctx.bodyAsClass(type);
        } catch (RuntimeException e) {
            throw new ApiException(400, "Cerere invalidă");
        }
        if (value == null) {
            throw new ApiException(400, "Cerere invalidă");
        }
        return value;
    }

    public static long id(String raw) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new ApiException(400, "ID invalid");
        }
    }

    public static Long optionalId(String raw) {
        if (raw == null || raw.isBlank() || raw.equals("null")) return null;
        return id(raw);
    }

    public static String clientIp(Context ctx) {
        if (AppConfig.TRUST_PROXY) {
            String fwd = ctx.header("X-Forwarded-For");
            if (fwd != null && !fwd.isBlank()) {
                return fwd.split(",")[0].trim();
            }
        }
        String ip = ctx.ip();
        return ip == null ? "unknown" : ip;
    }

    // numele fișierului e controlat de utilizator: encodat RFC 5987 (fără ghilimele/CR/LF injectabile în header)
    public static String contentDisposition(String disposition, String originalFilename) {
        String name = originalFilename == null || originalFilename.isBlank() ? "download" : originalFilename;
        String encoded = java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        return disposition + "; filename*=UTF-8''" + encoded;
    }

    // trimite conținutul unui fișier; inline doar pentru tipuri sigure (imagini, PDF, text), altfel mereu ca descărcare
    public static void sendFile(Context ctx, String filename, String contentType, byte[] data, boolean inline) {
        boolean showInline = inline && com.cloudestorage.service.FileTypeValidator.isInlineSafe(contentType);
        if (showInline) {
            String type = com.cloudestorage.service.FileTypeValidator.isTextLike(contentType)
                    ? "text/plain; charset=utf-8" : contentType;
            ctx.contentType(type);
            ctx.header("Content-Disposition", contentDisposition("inline", filename));
            if (!"application/pdf".equals(contentType)) {
                ctx.header("Content-Security-Policy", "default-src 'none'; sandbox");
            }
        } else {
            ctx.contentType("application/octet-stream");
            ctx.header("Content-Disposition", contentDisposition("attachment", filename));
        }
        ctx.header("Cache-Control", "private, no-store");
        ctx.result(data);
    }

    public static byte[] readUpload(io.javalin.http.UploadedFile uploaded, long maxBytes) throws java.io.IOException {
        if (uploaded == null) {
            throw new ApiException(400, "Niciun fișier trimis (câmp 'file' lipsă)");
        }
        if (uploaded.size() > maxBytes) {
            throw new ApiException(413, "Fișierul depășește limita de " + (maxBytes / (1024 * 1024)) + " MB");
        }
        try (java.io.InputStream in = uploaded.content()) {
            return in.readAllBytes();
        }
    }
}
