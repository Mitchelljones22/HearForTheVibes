package com.hereforthevibes.backend.plaid;

/**
 * A recurring charge Plaid found in a linked bank account. These are suggestions,
 * not saved subscriptions: the user decides which ones to add.
 * Dates are ISO strings (YYYY-MM-DD) to match the frontend's subscription types.
 *
 * @param billingCycle "monthly" or "yearly" when it maps onto the app's billing cycles, otherwise null
 * @param frequency    Plaid's raw frequency, e.g. MONTHLY, WEEKLY, ANNUALLY
 */
public record DetectedSubscription(
        String streamId,
        String name,
        String description,
        double lastAmount,
        double averageAmount,
        String frequency,
        String billingCycle,
        String lastChargeDate,
        String predictedNextDate,
        String category,
        String institutionName
) {
}
