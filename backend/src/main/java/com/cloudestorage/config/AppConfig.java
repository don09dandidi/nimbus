package com.cloudestorage.config;

// Setări citite din variabile de mediu (cu valori implicite sigure pentru producție).
public final class AppConfig {

    private AppConfig() {}

    // cookie "Secure": true în producție (TLS la reverse proxy/ingress); COOKIE_SECURE=false doar pentru test local pe http
    public static final boolean COOKIE_SECURE = !"false".equalsIgnoreCase(System.getenv("COOKIE_SECURE"));

    // limită per fișier; pod-ul K8s are 512Mi RAM iar upload-ul ține fișierul (+ varianta criptată) în memorie
    public static final long MAX_UPLOAD_BYTES = envLong("MAX_UPLOAD_MB", 50) * 1024 * 1024;

    // cota de stocare per utilizator (afișată în UI)
    public static final long STORAGE_LIMIT_BYTES = envLong("STORAGE_LIMIT_MB", 10 * 1024) * 1024 * 1024;

    public static final int SESSION_HOURS = 24;

    // doar când aplicația stă în spatele unui reverse proxy de încredere se citește X-Forwarded-For
    public static final boolean TRUST_PROXY = "true".equalsIgnoreCase(System.getenv("TRUST_PROXY"));

    public static final String ISSUER = "CloudEStorage";

    private static long envLong(String name, long def) {
        String v = System.getenv(name);
        if (v == null || v.isBlank()) return def;
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
