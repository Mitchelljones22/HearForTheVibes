package com.hereforthevibes.backend.password;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/** Deletes reset links a day after they expire, so the table doesn't grow forever. */
@Component
class PasswordResetTokenCleanup {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetTokenCleanup.class);
    private static final Duration KEEP_AFTER_EXPIRY = Duration.ofDays(1);

    private final PasswordResetTokenRepository resetTokens;

    PasswordResetTokenCleanup(PasswordResetTokenRepository resetTokens) {
        this.resetTokens = resetTokens;
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    @Transactional
    public void deleteExpiredTokens() {
        int deleted = resetTokens.deleteExpiredBefore(Instant.now().minus(KEEP_AFTER_EXPIRY));
        if (deleted > 0) log.info("Deleted {} expired password reset links", deleted);
    }
}
