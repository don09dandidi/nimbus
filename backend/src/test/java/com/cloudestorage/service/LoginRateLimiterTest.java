package com.cloudestorage.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class LoginRateLimiterTest {

    @Test
    void locksAfterMaxFailuresAndKeysAreIndependent() {
        LoginRateLimiter limiter = new LoginRateLimiter(3, Duration.ofMinutes(15), Duration.ofMinutes(15));
        limiter.recordFailure("u:ana");
        limiter.recordFailure("u:ana");
        assertEquals(0, limiter.secondsLocked("u:ana"));
        limiter.recordFailure("u:ana");
        assertTrue(limiter.secondsLocked("u:ana") > 0);
        assertEquals(0, limiter.secondsLocked("u:ion"));
    }

    @Test
    void successResetsCounter() {
        LoginRateLimiter limiter = new LoginRateLimiter(2, Duration.ofMinutes(15), Duration.ofMinutes(15));
        limiter.recordFailure("k");
        limiter.recordSuccess("k");
        limiter.recordFailure("k");
        assertEquals(0, limiter.secondsLocked("k"));
    }
}
