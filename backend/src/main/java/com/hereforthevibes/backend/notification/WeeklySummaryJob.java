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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/** Emails the weekly summary on Monday mornings to users who turned it on. */
@Component
public class WeeklySummaryJob {
    private static final Logger log = LoggerFactory.getLogger(WeeklySummaryJob.class);
    private static final int DAYS_AHEAD = 7;
    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);

    private final NotificationPreferencesService preferences;
    private final SubscriptionRepository subscriptions;
    private final NotificationMailer mailer;
    private final SendOnce sendOnce;
    private final AppTime time;

    WeeklySummaryJob(NotificationPreferencesService preferences, SubscriptionRepository subscriptions,
                     NotificationMailer mailer, SendOnce sendOnce, AppTime time) {
        this.preferences = preferences;
        this.subscriptions = subscriptions;
        this.mailer = mailer;
        this.sendOnce = sendOnce;
        this.time = time;
    }

    /** Returns how many summaries were sent. */
    @Scheduled(cron = "${app.notifications.summary-cron:0 0 8 * * MON}", zone = "${app.time-zone:America/Chicago}")
    public int sendWeeklySummaries() {
        long started = System.nanoTime();
        LocalDate today = time.today();
        String week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();

        int sent = 0;
        List<User> recipients = preferences.weeklySummaryRecipients();
        for (User user : recipients) {
            List<Subscription> active = subscriptions.findByUser_IdOrderByNextRenewalDateAsc(user.getId()).stream()
                    .filter(s -> s.getStatus() == Subscription.Status.ACTIVE)
                    .toList();
            List<NotificationMailer.Charge> comingUp = active.stream()
                    .filter(s -> !s.getNextRenewalDate().isBefore(today)
                            && !s.getNextRenewalDate().isAfter(today.plusDays(DAYS_AHEAD)))
                    .map(Charges::of)
                    .toList();

            if (sendOnce.send(user, SentNotification.Type.WEEKLY_SUMMARY, week,
                    () -> mailer.sendWeeklySummary(user.getEmail(), user.getFirstName(), active.size(),
                            monthlyTotal(active), comingUp))) {
                sent++;
            }
        }
        log.info("Weekly summary job: {} users opted in, {} summaries sent ({} ms)",
                recipients.size(), sent, (System.nanoTime() - started) / 1_000_000);
        return sent;
    }

    /** Yearly plans count as a twelfth of their price, like the dashboard's monthly total. */
    private static BigDecimal monthlyTotal(List<Subscription> active) {
        return active.stream()
                .map(s -> s.getBillingCycle() == Subscription.BillingCycle.YEARLY
                        ? s.getCost().divide(MONTHS_PER_YEAR, 2, RoundingMode.HALF_UP)
                        : s.getCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
