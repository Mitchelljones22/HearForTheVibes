package com.hereforthevibes.backend.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/** Forgets sent-email records once they can no longer cause a duplicate, so the table stays small. */
@Component
class SentNotificationCleanup {
    private static final Logger log = LoggerFactory.getLogger(SentNotificationCleanup.class);
    private static final Duration KEEP_FOR = Duration.ofDays(60);

    private final SentNotificationRepository sent;

    SentNotificationCleanup(SentNotificationRepository sent) {
        this.sent = sent;
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.DAYS)
    @Transactional
    public void deleteOldRecords() {
        int deleted = sent.deleteSentBefore(Instant.now().minus(KEEP_FOR));
        if (deleted > 0) log.info("Deleted {} old sent-email records", deleted);
    }
}
