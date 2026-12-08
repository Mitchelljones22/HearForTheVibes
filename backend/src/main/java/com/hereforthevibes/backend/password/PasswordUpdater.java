package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Sets a new password, the same way for an emailed reset and a change from the profile page:
 * rejects the current password, saves the new hash, cancels open reset links, and (after the
 * transaction commits) emails the owner. Changing the password also ends the user's other
 * sessions; see SessionValidationInterceptor.
 */
@Component
class PasswordUpdater {
    private static final Logger log = LoggerFactory.getLogger(PasswordUpdater.class);

    private final PasswordEncoder passwordEncoder;
    private final PasswordResetTokenRepository resetTokens;
    private final ApplicationEventPublisher events;

    PasswordUpdater(PasswordEncoder passwordEncoder, PasswordResetTokenRepository resetTokens,
                    ApplicationEventPublisher events) {
        this.passwordEncoder = passwordEncoder;
        this.resetTokens = resetTokens;
        this.events = events;
    }

    /** Must run inside the caller's transaction, so every step is saved or none is. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void update(User user, String newPassword) {
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new SamePasswordException();
        }
        user.changePassword(passwordEncoder.encode(newPassword));
        resetTokens.cancelOpenTokens(user.getId(), Instant.now());
        events.publishEvent(new PasswordChangedEvent(user.getId(), user.getEmail(), user.getFirstName()));
        log.info("Password changed for user {}", user.getId());
    }
}
