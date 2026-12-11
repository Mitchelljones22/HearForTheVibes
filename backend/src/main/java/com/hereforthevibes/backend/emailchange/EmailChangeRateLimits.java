package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.common.RateLimiter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Limits on email changes: per account, so a signed-in user can't use the app to flood
 * someone else's inbox with confirmation links; and per IP on the confirm link, against
 * guessing tokens (which 256 random bits already make hopeless).
 */
@Component
public class EmailChangeRateLimits {
    private final RateLimiter requestsByUser;
    private final RateLimiter confirmByIp;

    public EmailChangeRateLimits() {
        this(Clock.systemUTC());
    }

    public EmailChangeRateLimits(Clock clock) {
        requestsByUser = new RateLimiter(5, Duration.ofHours(1), Duration.ofSeconds(30), clock);
        confirmByIp = new RateLimiter(10, Duration.ofMinutes(15), Duration.ZERO, clock);
    }

    public boolean allowRequest(Long userId) {
        return requestsByUser.tryAcquire(userId.toString());
    }

    public boolean allowConfirm(String ip) {
        return confirmByIp.tryAcquire(ip);
    }

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    public void purgeExpired() {
        all().forEach(RateLimiter::purgeExpired);
    }

    /** Forgets every count. For tests, which share one instance. */
    public void clear() {
        all().forEach(RateLimiter::clear);
    }

    private List<RateLimiter> all() {
        return List.of(requestsByUser, confirmByIp);
    }
}
