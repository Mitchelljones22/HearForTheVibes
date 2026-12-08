package com.hereforthevibes.backend.subscription;

import com.hereforthevibes.backend.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class SubscriptionService {
    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;

    public SubscriptionService(SubscriptionRepository subscriptionRepository, UserRepository userRepository) {
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
    }

    /** The user's subscriptions, soonest renewal first. */
    public List<Subscription> list(Long userId) {
        return subscriptionRepository.findByUser_IdOrderByNextRenewalDateAsc(userId);
    }

    public Subscription create(Long userId, CreateSubscriptionRequest request) {
        String streamId = blankToNull(request.plaidStreamId());
        if (streamId != null && subscriptionRepository.existsByUser_IdAndPlaidStreamId(userId, streamId)) {
            throw new SubscriptionConflictException();
        }

        Subscription subscription = new Subscription(
                userRepository.getReferenceById(userId),
                request.serviceName().strip(),
                request.planTier() == null ? "" : request.planTier().strip(),
                Subscription.Category.valueOf(upper(request.category())),
                request.cost(),
                Subscription.BillingCycle.valueOf(upper(request.billingCycle())),
                request.nextRenewalDate(),
                streamId
        );
        try {
            return subscriptionRepository.saveAndFlush(subscription);
        } catch (DataIntegrityViolationException e) {
            // Two "Add" clicks raced past the check above; the unique constraint caught the second.
            if (streamId != null) throw new SubscriptionConflictException();
            throw e;
        }
    }

    /** Changes the status of one of the user's subscriptions; empty when it isn't theirs or doesn't exist. */
    @Transactional
    public Optional<Subscription> updateStatus(Long userId, Long subscriptionId, String status) {
        Optional<Subscription> subscription = subscriptionRepository.findByIdAndUser_Id(subscriptionId, userId);
        subscription.ifPresent(s -> s.setStatus(Subscription.Status.valueOf(upper(status))));
        return subscription;
    }

    private static String upper(String value) {
        return value.toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
