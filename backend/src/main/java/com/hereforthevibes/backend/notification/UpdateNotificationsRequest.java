package com.hereforthevibes.backend.notification;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/profile/notifications. Every setting is sent each time. */
public record UpdateNotificationsRequest(
        @NotNull(message = "Choose whether to get renewal reminders.")
        Boolean renewalReminders,
        @NotNull(message = "Choose 1, 3 or 7 days.")
        Integer reminderDaysBefore,
        @NotNull(message = "Choose whether to get the weekly summary.")
        Boolean weeklySummary,
        @NotNull(message = "Choose whether to get price change alerts.")
        Boolean priceChangeAlerts
) {
    @AssertTrue(message = "Choose 1, 3 or 7 days.")
    public boolean isReminderDaysAllowed() {
        return reminderDaysBefore == null || NotificationSettings.REMINDER_DAYS.contains(reminderDaysBefore);
    }

    NotificationSettings toSettings() {
        return new NotificationSettings(renewalReminders, reminderDaysBefore, weeklySummary, priceChangeAlerts);
    }
}
