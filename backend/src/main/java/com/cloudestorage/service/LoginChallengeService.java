package com.cloudestorage.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

// După parola corectă, pentru conturile cu 2FA se emite un "challenge" scurt (5 min, max 5 încercări de cod).
// Sesiunea reală se creează abia după verificarea codului TOTP.
public class LoginChallengeService {

    public static class Challenge {
        public final long userId;
        public final Instant expiresAt;
        public int attempts;

        Challenge(long userId, Instant expiresAt) {
            this.userId = userId;
            this.expiresAt = expiresAt;
        }
    }

    private static final int MAX_ATTEMPTS = 5;
    private static final long TTL_SECONDS = 300;

    private final Map<String, Challenge> challenges = new HashMap<>();
    private final SecureRandom random = new SecureRandom();

    public synchronized String create(long userId) {
        purge();
        byte[] b = new byte[32];
        random.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        challenges.put(token, new Challenge(userId, Instant.now().plusSeconds(TTL_SECONDS)));
        return token;
    }

    public synchronized Challenge get(String token) {
        if (token == null) return null;
        Challenge c = challenges.get(token);
        if (c == null) return null;
        if (Instant.now().isAfter(c.expiresAt)) {
            challenges.remove(token);
            return null;
        }
        return c;
    }

    // cod greșit: după MAX_ATTEMPTS încercări challenge-ul e invalidat
    public synchronized void recordFailure(String token) {
        Challenge c = challenges.get(token);
        if (c == null) return;
        c.attempts++;
        if (c.attempts >= MAX_ATTEMPTS) challenges.remove(token);
    }

    public synchronized void remove(String token) {
        challenges.remove(token);
    }

    private void purge() {
        Instant now = Instant.now();
        challenges.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt));
    }
}
