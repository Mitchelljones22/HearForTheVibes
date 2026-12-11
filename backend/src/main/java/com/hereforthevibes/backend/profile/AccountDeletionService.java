package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.common.AppTime;
import com.hereforthevibes.backend.password.IncorrectPasswordException;
import com.hereforthevibes.backend.plaid.PlaidService;
import com.hereforthevibes.backend.subscription.SubscriptionRepository;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Permanently deletes the logged-in user's own account once they confirm their password.
 *
 * Only ever touches rows owned by the given user ID, which comes from the session:
 *   - linked banks: access tokens revoked at Plaid, then deleted by owner (PlaidService)
 *   - subscriptions: deleted by owner
 *   - the user row, by primary key. Reset tokens, email change tokens, notification
 *     preferences and sent-notification records go with it (ON DELETE CASCADE).
 * Every query is a Spring Data derived query with the ID bound as a parameter. It all runs in
 * one transaction, so if any step fails nothing is deleted. A thank-you email goes to the
 * account's address only once the deletion has committed (AccountDeletedNotifier).
 */
@Service
public class AccountDeletionService {
    private final UserRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PlaidService plaidService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final AppTime time;

    public AccountDeletionService(UserRepository userRepository, SubscriptionRepository subscriptionRepository,
                                  PlaidService plaidService, PasswordEncoder passwordEncoder,
                                  ApplicationEventPublisher events, AppTime time) {
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.plaidService = plaidService;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.time = time;
    }

    /** Throws IncorrectPasswordException (nothing deleted) when the password is wrong. */
    @Transactional
    public void delete(Long userId, String password) {
        Objects.requireNonNull(userId, "userId");
        User user = userRepository.findById(userId).orElseThrow(AccountNotFoundException::new);
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new IncorrectPasswordException();
        }

        plaidService.removeAllBanks(user.getId());
        subscriptionRepository.deleteByUser_Id(user.getId());
        userRepository.delete(user);
        userRepository.flush();
        events.publishEvent(new AccountDeletedEvent(user.getId(), user.getEmail(), user.getFirstName(),
                time.dateOf(user.getCreatedAt()), time.today()));
    }
}
