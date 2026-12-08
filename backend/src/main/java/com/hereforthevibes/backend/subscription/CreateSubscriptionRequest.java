package com.hereforthevibes.backend.subscription;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /api/subscriptions. Values use the frontend's lowercase spellings
 * (e.g. "entertainment", "monthly"); dates are YYYY-MM-DD.
 *
 * @param plaidStreamId set only when adding a charge Plaid found, so it can't be added twice
 */
public record CreateSubscriptionRequest(
        @NotBlank(message = "Service name is required.")
        @Size(max = 100, message = "Service name must be 100 characters or fewer.")
        String serviceName,

        @Size(max = 100, message = "Plan must be 100 characters or fewer.")
        String planTier,

        @NotBlank(message = "Pick a category.")
        @Pattern(regexp = "developer|design|cloud|productivity|entertainment|communication|other",
                message = "Pick a category.")
        String category,

        @NotNull(message = "Cost is required.")
        @DecimalMin(value = "0.01", message = "Cost must be more than $0.")
        @DecimalMax(value = "100000", message = "Cost must be $100,000 or less.")
        @Digits(integer = 6, fraction = 2, message = "Cost can have at most 2 decimal places.")
        BigDecimal cost,

        @NotBlank(message = "Pick a billing cycle.")
        @Pattern(regexp = "monthly|yearly", message = "Pick a billing cycle.")
        String billingCycle,

        @NotNull(message = "Next renewal date is required.")
        LocalDate nextRenewalDate,

        @Size(max = 200)
        String plaidStreamId
) {
}
