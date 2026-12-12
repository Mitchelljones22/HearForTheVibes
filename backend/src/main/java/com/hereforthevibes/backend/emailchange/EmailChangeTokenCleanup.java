package com.hereforthevibes.backend.emailchange;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/** Deletes email change links a day after they expire, so the table doesn't grow forever. */
@Component
class EmailChangeTokenCleanup {
    private static final Logger log = LoggerFactory.getLogger(EmailChangeTokenCleanup.class);
    private static final Duration KEEP_AFTER_EXPIRY = Duration.ofDays(1);

    private final EmailChangeTokenRepository tokens;

    EmailChangeTokenCleanup(EmailChangeTokenRepository tokens) {
        this.tokens = tokens;
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    @Transactional
    public void deleteExpiredTokens() {
        int deleted = tokens.deleteExpiredBefore(Instant.now().minus(KEEP_AFTER_EXPIRY));
        if (deleted > 0) log.info("Deleted {} expired email change links", deleted);
    }
}
