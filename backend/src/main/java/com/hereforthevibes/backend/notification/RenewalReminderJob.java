package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.common.AppTime;
import com.hereforthevibes.backend.mail.NotificationMailer;
import com.hereforthevibes.backend.subscription.Subscription;
import com.hereforthevibes.backend.subscription.SubscriptionRepository;
import com.hereforthevibes.backend.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Emails renewal reminders once a day. A subscription gets one reminder per renewal date, as
 * soon as it's inside the user's chosen window (1, 3 or 7 days), so a missed run catches up
 * the next day instead of skipping the reminder.
 */
@Component
public class RenewalReminderJob {
    private static final Logger log = LoggerFactory.getLogger(RenewalReminderJob.class);
    private final SubscriptionRepository subscriptions;
    private final NotificationPreferencesService preferences;
    private final NotificationMailer mailer;
    private final SendOnce sendOnce;
    private final AppTime time;

    RenewalReminderJob(SubscriptionRepository subscriptions, NotificationPreferencesService preferences,
                       NotificationMailer mailer, SendOnce sendOnce, AppTime time) {
        this.subscriptions = subscriptions;
        this.preferences = preferences;
        this.mailer = mailer;
        this.sendOnce = sendOnce;
        this.time = time;
    }

    /** Returns how many reminders were sent. */
    @Scheduled(cron = "${app.notifications.reminder-cron:0 0 8 * * *}", zone = "${app.time-zone:America/Chicago}")
    public int sendDueReminders() {
        long started = System.nanoTime();
        LocalDate today = time.today();
        List<Subscription> due = subscriptions.findRenewingBetween(
                Subscription.Status.ACTIVE, today, today.plusDays(NotificationSettings.MAX_REMINDER_DAYS));
        Map<Long, NotificationSettings> settings = preferences.getAll(
                due.stream().map(s -> s.getUser().getId()).collect(Collectors.toSet()));

        int sent = 0;
        for (Subscription subscription : due) {
            User user = subscription.getUser();
            NotificationSettings userSettings = settings.get(user.getId());
            if (!userSettings.renewalReminders()) continue;
            if (subscription.getNextRenewalDate().isAfter(today.plusDays(userSettings.reminderDaysBefore()))) continue;

            String key = subscription.getId() + ":" + subscription.getNextRenewalDate();
            if (sendOnce.send(user, SentNotification.Type.RENEWAL_REMINDER, key,
                    () -> mailer.sendRenewalReminder(user.getEmail(), user.getFirstName(), Charges.of(subscription)))) {
                sent++;
            }
        }
        log.info("Renewal reminder job: {} renewals in the next {} days, {} reminders sent ({} ms)",
                due.size(), NotificationSettings.MAX_REMINDER_DAYS, sent, (System.nanoTime() - started) / 1_000_000);
        return sent;
    }
}
