package com.hereforthevibes.backend.subscription;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * A subscription as the browser sees it. Matches the frontend's Subscription type
 * (frontend/src/types/subscription.ts): lowercase values, YYYY-MM-DD dates.
 */
public record SubscriptionResponse(
        Long id,
        String serviceName,
        String planTier,
        String category,
        BigDecimal cost,
        String billingCycle,
        String nextRenewalDate,
        String status,
        String plaidStreamId
) {
    public static SubscriptionResponse from(Subscription s) {
        return new SubscriptionResponse(
                s.getId(),
                s.getServiceName(),
                s.getPlanTier(),
                lower(s.getCategory()),
                s.getCost(),
                lower(s.getBillingCycle()),
                s.getNextRenewalDate().toString(),
                lower(s.getStatus()),
                s.getPlaidStreamId()
        );
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
