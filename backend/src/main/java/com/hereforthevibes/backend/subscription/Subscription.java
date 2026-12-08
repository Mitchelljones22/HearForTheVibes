package com.hereforthevibes.backend.subscription;

import com.hereforthevibes.backend.user.User;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A subscription the user is tracking, added by hand or from a charge Plaid found
 * in a linked bank. This table is the app's one list of subscriptions: the
 * dashboard and analytics read from it, never from Plaid directly.
 */
@Entity
@Table(
        name = "subscriptions",
        // The same bank charge can only be added once per user. PostgreSQL allows
        // any number of NULLs here, so manual entries (no stream ID) aren't affected.
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "plaid_stream_id"}),
        indexes = @Index(columnList = "user_id")
)
public class Subscription {

    public enum Category { DEVELOPER, DESIGN, CLOUD, PRODUCTIVITY, ENTERTAINMENT, COMMUNICATION, OTHER }

    public enum BillingCycle { MONTHLY, YEARLY }

    public enum Status { ACTIVE, PAUSED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String serviceName;

    @Column(nullable = false, length = 100)
    private String planTier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    /** Price per billing cycle in US dollars. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal cost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BillingCycle billingCycle;

    @Column(nullable = false)
    private LocalDate nextRenewalDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    /** Plaid's ID for the recurring charge this came from; null for manual entries. */
    @Column(name = "plaid_stream_id")
    private String plaidStreamId;

    @Column(nullable = false)
    private Instant createdAt;

    protected Subscription() {
    }

    public Subscription(User user, String serviceName, String planTier, Category category, BigDecimal cost,
                        BillingCycle billingCycle, LocalDate nextRenewalDate, String plaidStreamId) {
        this.user = user;
        this.serviceName = serviceName;
        this.planTier = planTier;
        this.category = category;
        this.cost = cost;
        this.billingCycle = billingCycle;
        this.nextRenewalDate = nextRenewalDate;
        this.status = Status.ACTIVE;
        this.plaidStreamId = plaidStreamId;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getPlanTier() {
        return planTier;
    }

    public Category getCategory() {
        return category;
    }

    public BigDecimal getCost() {
        return cost;
    }

    public BillingCycle getBillingCycle() {
        return billingCycle;
    }

    public LocalDate getNextRenewalDate() {
        return nextRenewalDate;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getPlaidStreamId() {
        return plaidStreamId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
