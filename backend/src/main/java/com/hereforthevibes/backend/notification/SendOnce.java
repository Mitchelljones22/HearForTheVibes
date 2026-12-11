package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Sends a notification email at most once. The send is claimed by saving a SentNotification
 * row first: if another run already saved it, the unique constraint stops this one. If the
 * email then fails, the claim is removed so the next run tries again.
 */
@Component
class SendOnce {
    private static final Logger log = LoggerFactory.getLogger(SendOnce.class);

    private final SentNotificationRepository sent;

    SendOnce(SentNotificationRepository sent) {
        this.sent = sent;
    }

    /** Returns true when the email went out on this call. */
    boolean send(User user, SentNotification.Type type, String referenceKey, Runnable sendEmail) {
        if (sent.existsByUser_IdAndTypeAndReferenceKey(user.getId(), type, referenceKey)) return false;

        SentNotification claim;
        try {
            claim = sent.saveAndFlush(new SentNotification(user, type, referenceKey));
        } catch (DataIntegrityViolationException alreadyClaimed) {
            return false;
        }

        try {
            sendEmail.run();
            log.info("Sent {} to user {}", type, user.getId());
            return true;
        } catch (RuntimeException e) {
            sent.delete(claim);
            // The exception's message can contain the email address, so only its type is logged.
            log.error("Could not send {} to user {}: {}", type, user.getId(), e.getClass().getSimpleName());
            return false;
        }
    }
}
