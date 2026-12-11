package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.subscription.Subscription;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * An in-app alert for a subscription that renews soon. The browser writes the wording; the
 * id stays the same for one renewal, so a dismissed alert stays dismissed.
 */
public record UpcomingRenewal(
        String id,
        Long subscriptionId,
        String serviceName,
        BigDecimal cost,
        String billingCycle,
        String renewalDate,
        long daysUntil
) {
    static UpcomingRenewal of(Subscription s, LocalDate today) {
        return new UpcomingRenewal(
                "renewal-" + s.getId() + "-" + s.getNextRenewalDate(),
                s.getId(),
                s.getServiceName(),
                s.getCost(),
                s.getBillingCycle().name().toLowerCase(Locale.ROOT),
                s.getNextRenewalDate().toString(),
                ChronoUnit.DAYS.between(today, s.getNextRenewalDate()));
    }
}
