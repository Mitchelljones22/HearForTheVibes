package com.hereforthevibes.backend.plaid;

import com.hereforthevibes.backend.user.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * One bank connection made through Plaid Link ("Item" in Plaid's terms).
 * The access token lets the backend read that bank's data, so it never leaves
 * the server: it's excluded from JSON and only used in PlaidService.
 */
@Entity
@Table(
        name = "plaid_items",
        uniqueConstraints = @UniqueConstraint(columnNames = "item_id")
)
public class PlaidItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;

    @Column(name = "item_id", nullable = false)
    @JsonIgnore
    private String itemId;

    @Column(nullable = false)
    @JsonIgnore
    private String accessToken;

    private String institutionName;

    @Column(nullable = false)
    private Instant linkedAt;

    protected PlaidItem() {
    }

    public PlaidItem(User user, String itemId, String accessToken, String institutionName) {
        this.user = user;
        this.itemId = itemId;
        this.accessToken = accessToken;
        this.institutionName = institutionName;
        this.linkedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getItemId() {
        return itemId;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public Instant getLinkedAt() {
        return linkedAt;
    }
}
