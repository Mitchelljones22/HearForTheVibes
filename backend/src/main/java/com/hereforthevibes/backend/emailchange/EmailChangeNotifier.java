package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.mail.AccountMailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Sends the email-change emails after the change is saved; nothing goes out for a rolled-back request. */
@Component
class EmailChangeNotifier {
    private static final Logger log = LoggerFactory.getLogger(EmailChangeNotifier.class);

    private final AccountMailer mailer;

    EmailChangeNotifier(AccountMailer mailer) {
        this.mailer = mailer;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRequested(EmailChangeEvents.Requested event) {
        try {
            mailer.sendEmailChangeLink(event.newEmail(), event.firstName(), event.token(),
                    EmailChangeService.TOKEN_LIFETIME);
            mailer.sendEmailChangeRequestedNotice(event.currentEmail(), event.firstName(), event.newEmail());
        } catch (RuntimeException e) {
            // The exception's message can contain email addresses, so only its type is logged.
            log.error("Could not send email change emails for user {}: {}",
                    event.userId(), e.getClass().getSimpleName());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onConfirmed(EmailChangeEvents.Confirmed event) {
        try {
            mailer.sendEmailChangedNotice(event.oldEmail(), event.firstName(), event.newEmail());
        } catch (RuntimeException e) {
            log.error("Could not send the email changed notice for user {}: {}",
                    event.userId(), e.getClass().getSimpleName());
        }
    }
}
