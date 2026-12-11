package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.mail.AccountMailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Emails a thank-you to the account's address after the deletion has been saved. */
@Component
class AccountDeletedNotifier {
    private static final Logger log = LoggerFactory.getLogger(AccountDeletedNotifier.class);

    private final AccountMailer mailer;

    AccountDeletedNotifier(AccountMailer mailer) {
        this.mailer = mailer;
    }

    // AFTER_COMMIT: no email when the deletion failed and was rolled back.
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAccountDeleted(AccountDeletedEvent event) {
        try {
            mailer.sendAccountDeletedNotice(event.email(), event.firstName(), event.createdOn(), event.deletedOn());
        } catch (RuntimeException e) {
            // The exception's message can contain the email address, so only its type is logged.
            log.error("Could not send the account deleted email for user {}: {}",
                    event.userId(), e.getClass().getSimpleName());
        }
    }
}
