package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.RateLimiter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Limits on the password reset endpoints, against inbox flooding and brute force.
 * Limits by email apply to whatever was typed, registered or not, so being limited
 * doesn't reveal whether an account exists.
 */
@Component
public class AuthRateLimits {
    private final RateLimiter forgotPasswordByIp;
    private final RateLimiter forgotPasswordByEmail;
    private final RateLimiter resetPasswordByIp;

    public AuthRateLimits() {
        this(Clock.systemUTC());
    }

    public AuthRateLimits(Clock clock) {
        forgotPasswordByIp = new RateLimiter(10, Duration.ofHours(1), Duration.ZERO, clock);
        forgotPasswordByEmail = new RateLimiter(5, Duration.ofHours(1), Duration.ofSeconds(60), clock);
        resetPasswordByIp = new RateLimiter(10, Duration.ofMinutes(15), Duration.ZERO, clock);
    }

    /** The IP is checked first, so one IP can't fill memory with counts for made-up emails. */
    public boolean allowForgotPassword(String ip, String email) {
        return forgotPasswordByIp.tryAcquire(ip) && forgotPasswordByEmail.tryAcquire(email);
    }

    public boolean allowResetPassword(String ip) {
        return resetPasswordByIp.tryAcquire(ip);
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
        return List.of(forgotPasswordByIp, forgotPasswordByEmail, resetPasswordByIp);
    }
}
