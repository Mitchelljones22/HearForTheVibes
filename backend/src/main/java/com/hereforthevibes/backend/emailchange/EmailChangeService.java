package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.common.SecureTokens;
import com.hereforthevibes.backend.password.PasswordResetTokenRepository;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Changes a user's email in two steps. The request (from the profile page, with the current
 * password) emails a link to the new address and a heads-up to the current one; the account
 * keeps its current email until the link is opened. So a typo can't lock anyone out, and
 * someone with a stolen session can't quietly point the account (and its password reset
 * emails) at an address they own.
 */
@Service
public class EmailChangeService {
    static final Duration TOKEN_LIFETIME = Duration.ofMinutes(60);
    private static final Logger log = LoggerFactory.getLogger(EmailChangeService.class);

    private final EmailChangeTokenRepository tokens;
    private final PasswordResetTokenRepository resetTokens;
    private final UserRepository userRepository;
    private final EmailChangeRateLimits rateLimits;
    private final ApplicationEventPublisher events;

    public EmailChangeService(EmailChangeTokenRepository tokens, PasswordResetTokenRepository resetTokens,
                              UserRepository userRepository, EmailChangeRateLimits rateLimits,
                              ApplicationEventPublisher events) {
        this.tokens = tokens;
        this.resetTokens = resetTokens;
        this.userRepository = userRepository;
        this.rateLimits = rateLimits;
        this.events = events;
    }

    /**
     * Starts a change to newEmail. The caller has already checked the current password and
     * that no other account uses newEmail. Runs in the caller's transaction, so the emails
     * only go out if the whole profile update is saved.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requestChange(User user, String newEmail) {
        if (!rateLimits.allowRequest(user.getId())) throw new TooManyEmailChangesException();

        Instant now = Instant.now();
        tokens.cancelOpenTokens(user.getId(), now);
        String token = SecureTokens.generate();
        tokens.save(new EmailChangeToken(user, SecureTokens.hash(token), newEmail, now, now.plus(TOKEN_LIFETIME)));
        events.publishEvent(new EmailChangeEvents.Requested(
                user.getId(), user.getFirstName(), user.getEmail(), newEmail, token));
        log.info("Email change requested for user {}", user.getId());
    }

    /** The address waiting for confirmation, if there is an open request. */
    public Optional<String> pendingEmail(Long userId) {
        return tokens.findFirstByUser_IdAndUsedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now())
                .map(EmailChangeToken::getNewEmail);
    }

    /**
     * Applies the change from an emailed link and returns the updated user. The link is used
     * up first, in one statement; if the change then fails, the transaction rolls back.
     */
    @Transactional
    public User confirm(String token) {
        String tokenHash = SecureTokens.hash(token);
        Instant now = Instant.now();
        if (tokens.markUsed(tokenHash, now) != 1) throw new InvalidEmailChangeTokenException();

        EmailChangeToken change = tokens.findByTokenHash(tokenHash).orElseThrow(InvalidEmailChangeTokenException::new);
        User user = change.getUser();
        String oldEmail = user.getEmail();
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(change.getNewEmail(), user.getId())) {
            throw new EmailTakenException();
        }

        user.setEmail(change.getNewEmail());
        userRepository.flush();
        // Reset links already sent to the old address stop working.
        resetTokens.cancelOpenTokens(user.getId(), now);
        events.publishEvent(new EmailChangeEvents.Confirmed(user.getId(), user.getFirstName(), oldEmail,
                user.getEmail()));
        log.info("Email changed for user {}", user.getId());
        return user;
    }
}
