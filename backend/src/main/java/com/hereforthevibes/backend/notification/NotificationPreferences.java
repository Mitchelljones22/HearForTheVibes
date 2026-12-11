package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A user's notification choices, one row per user. A user with no row yet gets
 * NotificationSettings.DEFAULTS; the row is created the first time they change a setting.
 */
@Entity
@Table(name = "notification_preferences")
public class NotificationPreferences {

    @Id
    private Long userId;

    // Shares the user's ID as its primary key; deleting the account deletes this row.
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false)
    private boolean renewalReminders;

    @Column(nullable = false)
    private int reminderDaysBefore;

    @Column(nullable = false)
    private boolean weeklySummary;

    @Column(nullable = false)
    private boolean priceChangeAlerts;

    protected NotificationPreferences() {
    }

    NotificationPreferences(User user, NotificationSettings settings) {
        this.user = user;
        apply(settings);
    }

    void apply(NotificationSettings settings) {
        this.renewalReminders = settings.renewalReminders();
        this.reminderDaysBefore = settings.reminderDaysBefore();
        this.weeklySummary = settings.weeklySummary();
        this.priceChangeAlerts = settings.priceChangeAlerts();
    }

    NotificationSettings toSettings() {
        return new NotificationSettings(renewalReminders, reminderDaysBefore, weeklySummary, priceChangeAlerts);
    }

    public Long getUserId() {
        return userId;
    }

    public User getUser() {
        return user;
    }
}
