package com.hereforthevibes.backend.common;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTests {

    /** A clock the test moves forward by hand. */
    private static final class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    private final ManualClock clock = new ManualClock();

    @Test
    void allowsUpToTheLimitInAWindow() {
        RateLimiter limiter = new RateLimiter(3, Duration.ofMinutes(10), Duration.ZERO, clock);
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("a")).isFalse();
        assertThat(limiter.tryAcquire("b")).as("other keys are counted separately").isTrue();
    }

    @Test
    void allowsAgainOnceOldRequestsLeaveTheWindow() {
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(10), Duration.ZERO, clock);
        assertThat(limiter.tryAcquire("a")).isTrue();
        clock.advance(Duration.ofMinutes(9));
        assertThat(limiter.tryAcquire("a")).isFalse();
        clock.advance(Duration.ofMinutes(1));
        assertThat(limiter.tryAcquire("a")).isTrue();
    }

    @Test
    void requiresTheMinimumIntervalBetweenRequests() {
        RateLimiter limiter = new RateLimiter(5, Duration.ofHours(1), Duration.ofSeconds(60), clock);
        assertThat(limiter.tryAcquire("a")).isTrue();
        clock.advance(Duration.ofSeconds(59));
        assertThat(limiter.tryAcquire("a")).isFalse();
        clock.advance(Duration.ofSeconds(1));
        assertThat(limiter.tryAcquire("a")).isTrue();
    }

    @Test
    void deniedRequestsDoNotCount() {
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(10), Duration.ZERO, clock);
        limiter.tryAcquire("a");
        clock.advance(Duration.ofMinutes(5));
        limiter.tryAcquire("a");
        clock.advance(Duration.ofMinutes(5));
        assertThat(limiter.tryAcquire("a")).isTrue();
    }

    @Test
    void purgeForgetsKeysWithNoRecentRequests() {
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(10), Duration.ZERO, clock);
        limiter.tryAcquire("a");
        clock.advance(Duration.ofMinutes(10));
        limiter.purgeExpired();
        assertThat(limiter.tryAcquire("a")).isTrue();
    }
}
