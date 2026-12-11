package com.hereforthevibes.backend.notification;

import java.util.Set;

/**
 * A user's notification choices as the browser sees them. Matches NotificationPreferences in
 * frontend/src/types/profile.ts.
 *
 * @param reminderDaysBefore how many days before a renewal the reminder goes out: 1, 3 or 7
 */
public record NotificationSettings(
        boolean renewalReminders,
        int reminderDaysBefore,
        boolean weeklySummary,
        boolean priceChangeAlerts
) {
    public static final Set<Integer> REMINDER_DAYS = Set.of(1, 3, 7);
    public static final int MAX_REMINDER_DAYS = 7;

    /** For users who haven't changed anything: renewal reminders on, the other emails off until asked for. */
    public static final NotificationSettings DEFAULTS = new NotificationSettings(true, 3, false, false);
}
