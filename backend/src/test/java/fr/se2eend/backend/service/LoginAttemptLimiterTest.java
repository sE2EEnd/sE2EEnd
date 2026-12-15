package fr.se2eend.backend.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptLimiterTest {

    private final AtomicLong now = new AtomicLong(1_000_000);
    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(now.get()); }
    };

    @Test
    void blocksClientAfterMaxFailures_untilWindowEnds() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(100, 3, 60, clock);
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.retryAfterSeconds("admin", "1.1.1.1")).isZero();
            limiter.recordFailure("admin", "1.1.1.1");
        }
        assertThat(limiter.retryAfterSeconds("admin", "1.1.1.1")).isEqualTo(60);
        assertThat(limiter.retryAfterSeconds("admin", "2.2.2.2")).isZero();

        now.addAndGet(60_000);
        assertThat(limiter.retryAfterSeconds("admin", "1.1.1.1")).isZero();
    }

    @Test
    void blocksUsernameAcrossClients_caseInsensitively() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(2, 100, 60, clock);
        limiter.recordFailure("admin", "1.1.1.1");
        limiter.recordFailure("ADMIN", "2.2.2.2");
        assertThat(limiter.retryAfterSeconds("admin", "3.3.3.3")).isPositive();
        assertThat(limiter.retryAfterSeconds("other", "3.3.3.3")).isZero();
    }

    @Test
    void resetClearsUsernameAndClient() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(1, 1, 60, clock);
        limiter.recordFailure("admin", "1.1.1.1");
        limiter.reset("admin", "1.1.1.1");
        assertThat(limiter.retryAfterSeconds("admin", "1.1.1.1")).isZero();
    }
}
