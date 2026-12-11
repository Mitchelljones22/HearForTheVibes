package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.mail.AccountMailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Handles a forgot-password request in the background. The HTTP response goes out before
 * the database lookup, so it takes the same time whether or not the email is registered,
 * and nobody can use it to find out which emails have accounts.
 */
@Component
class ResetLinkSender {
    private static final Logger log = LoggerFactory.getLogger(ResetLinkSender.class);

    private final PasswordResetService passwordResetService;
    private final AccountMailer mailer;

    ResetLinkSender(PasswordResetService passwordResetService, AccountMailer mailer) {
        this.passwordResetService = passwordResetService;
        this.mailer = mailer;
    }

    @Async
    public void sendIfRegistered(String email) {
        try {
            passwordResetService.issueToken(email).ifPresentOrElse(
                    issued -> {
                        mailer.sendPasswordResetLink(issued.email(), issued.firstName(), issued.token(),
                                PasswordResetService.TOKEN_LIFETIME);
                        log.info("Password reset link sent for user {}", issued.userId());
                    },
                    () -> log.info("Password reset requested for an email with no account"));
        } catch (RuntimeException e) {
            // The exception's message can contain the email address, so only its type is logged.
            log.error("Could not send a password reset link: {}", e.getClass().getSimpleName());
        }
    }
}
