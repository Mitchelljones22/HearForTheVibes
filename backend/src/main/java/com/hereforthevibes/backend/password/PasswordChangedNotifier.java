package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.mail.AccountMailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Emails the account owner after a password change has been saved. */
@Component
class PasswordChangedNotifier {
    private static final Logger log = LoggerFactory.getLogger(PasswordChangedNotifier.class);

    private final AccountMailer mailer;

    PasswordChangedNotifier(AccountMailer mailer) {
        this.mailer = mailer;
    }

    // AFTER_COMMIT: no email for a change that was rolled back.
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPasswordChanged(PasswordChangedEvent event) {
        try {
            mailer.sendPasswordChangedNotice(event.email(), event.firstName());
        } catch (RuntimeException e) {
            // The exception's message can contain the email address, so only its type is logged.
            log.error("Could not send the password changed email for user {}: {}",
                    event.userId(), e.getClass().getSimpleName());
        }
    }
}
