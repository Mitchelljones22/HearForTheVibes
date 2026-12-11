package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.common.AppTime;
import com.hereforthevibes.backend.subscription.Subscription;
import com.hereforthevibes.backend.subscription.SubscriptionRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/** The in-app alerts (popups) for the logged-in user, following their notification settings. */
@Service
public class NotificationService {
    private final NotificationPreferencesService preferences;
    private final SubscriptionRepository subscriptions;
    private final AppTime time;

    public NotificationService(NotificationPreferencesService preferences, SubscriptionRepository subscriptions,
                               AppTime time) {
        this.preferences = preferences;
        this.subscriptions = subscriptions;
        this.time = time;
    }

    /** Active subscriptions renewing within the user's reminder window; empty when reminders are off. */
    public List<UpcomingRenewal> upcomingRenewals(Long userId) {
        NotificationSettings settings = preferences.get(userId);
        if (!settings.renewalReminders()) return List.of();

        LocalDate today = time.today();
        return subscriptions.findByUser_IdAndStatusAndNextRenewalDateBetweenOrderByNextRenewalDateAsc(
                        userId, Subscription.Status.ACTIVE, today, today.plusDays(settings.reminderDaysBefore()))
                .stream()
                .map(s -> UpcomingRenewal.of(s, today))
                .toList();
    }
}
