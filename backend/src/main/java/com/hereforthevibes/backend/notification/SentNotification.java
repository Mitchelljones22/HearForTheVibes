package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * Records each notification email that went out, so a job that runs again (a restart, a
 * second server) never sends the same reminder twice. The unique constraint enforces it.
 */
@Entity
@Table(
        name = "sent_notifications",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "type", "reference_key"})
)
public class SentNotification {

    public enum Type { RENEWAL_REMINDER, WEEKLY_SUMMARY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Type type;

    /** What it was about: "subscriptionId:renewalDate" for a reminder, the week's Monday for a summary. */
    @Column(name = "reference_key", nullable = false, length = 100)
    private String referenceKey;

    @Column(nullable = false)
    private Instant sentAt;

    protected SentNotification() {
    }

    SentNotification(User user, Type type, String referenceKey) {
        this.user = user;
        this.type = type;
        this.referenceKey = referenceKey;
        this.sentAt = Instant.now();
    }
}
