package com.cloudestorage.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

// Limitare încercări eșuate (anti brute-force): după N eșecuri într-o fereastră de timp, cheia e blocată.
// Instanțe separate pentru username, IP și parole de link. Stare în memorie (single-replica; resetată la restart).
public class LoginRateLimiter {

    private static class State {
        int failures;
        Instant windowStart;
        Instant lockedUntil;
    }

    private final int maxFailures;
    private final Duration window;
    private final Duration lockout;
    private final Map<String, State> states = new HashMap<>();

    public LoginRateLimiter(int maxFailures, Duration window, Duration lockout) {
        this.maxFailures = maxFailures;
        this.window = window;
        this.lockout = lockout;
    }

    // secunde rămase de blocare (0 = permis)
    public synchronized long secondsLocked(String key) {
        State s = states.get(key);
        if (s == null || s.lockedUntil == null) return 0;
        long remaining = Duration.between(Instant.now(), s.lockedUntil).getSeconds();
        if (remaining <= 0) {
            states.remove(key);
            return 0;
        }
        return remaining;
    }

    public synchronized void recordFailure(String key) {
        Instant now = Instant.now();
        if (states.size() > 20_000) purge(now);
        State s = states.computeIfAbsent(key, k -> new State());
        if (s.windowStart == null || now.isAfter(s.windowStart.plus(window))) {
            s.windowStart = now;
            s.failures = 0;
        }
        s.failures++;
        if (s.failures >= maxFailures) {
            s.lockedUntil = now.plus(lockout);
        }
    }

    public synchronized void recordSuccess(String key) {
        states.remove(key);
    }

    private void purge(Instant now) {
        states.entrySet().removeIf(e -> {
            State s = e.getValue();
            boolean lockExpired = s.lockedUntil == null || now.isAfter(s.lockedUntil);
            boolean windowExpired = s.windowStart == null || now.isAfter(s.windowStart.plus(window));
            return lockExpired && windowExpired;
        });
    }
}
