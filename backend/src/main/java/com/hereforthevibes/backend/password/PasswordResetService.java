package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.SecureTokens;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Creates emailed reset links and uses them to set a new password. */
@Service
public class PasswordResetService {
    static final Duration TOKEN_LIFETIME = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordUpdater passwordUpdater;

    public PasswordResetService(UserRepository userRepository, PasswordResetTokenRepository resetTokens,
                                PasswordUpdater passwordUpdater) {
        this.userRepository = userRepository;
        this.resetTokens = resetTokens;
        this.passwordUpdater = passwordUpdater;
    }

    /**
     * A new reset link for the account with this email, or empty when there is no such account.
     * Older links for the account stop working. Only the token's hash is saved.
     */
    @Transactional
    public Optional<IssuedResetToken> issueToken(String email) {
        Optional<User> found = userRepository.findByEmail(email);
        if (found.isEmpty()) return Optional.empty();
        User user = found.get();

        Instant now = Instant.now();
        resetTokens.cancelOpenTokens(user.getId(), now);
        String token = SecureTokens.generate();
        resetTokens.save(new PasswordResetToken(user, SecureTokens.hash(token), now, now.plus(TOKEN_LIFETIME)));
        return Optional.of(new IssuedResetToken(user.getId(), user.getEmail(), user.getFirstName(), token));
    }

    /**
     * Sets a new password using an emailed link. The link is used up first, in one statement,
     * so two requests with the same link can't both succeed. If the new password is then
     * rejected, the transaction rolls back and the link still works for another try.
     */
    @Transactional
    public void resetPassword(String token, String newPassword) {
        String tokenHash = SecureTokens.hash(token);
        if (resetTokens.markUsed(tokenHash, Instant.now()) != 1) {
            throw new InvalidResetTokenException();
        }
        User user = resetTokens.findByTokenHash(tokenHash)
                .orElseThrow(InvalidResetTokenException::new)
                .getUser();
        passwordUpdater.update(user, newPassword);
    }

    /** A reset link that was just created. Holds the only copy of the raw token. */
    public record IssuedResetToken(Long userId, String email, String firstName, String token) {
        @Override
        public String toString() {
            return "IssuedResetToken[userId=" + userId + "]";
        }
    }
}
