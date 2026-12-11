package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * A requested email change, waiting for the new address to confirm it. Only the SHA-256 hash
 * of the emailed token is stored (see SecureTokens). Works once, until expiresAt; usedAt is
 * set when it's confirmed or replaced by a newer request.
 */
@Entity
@Table(
        name = "email_change_tokens",
        uniqueConstraints = @UniqueConstraint(columnNames = "token_hash"),
        indexes = @Index(columnList = "user_id")
)
public class EmailChangeToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false, columnDefinition = "text")
    private String newEmail;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant usedAt;

    protected EmailChangeToken() {
    }

    EmailChangeToken(User user, String tokenHash, String newEmail, Instant createdAt, Instant expiresAt) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.newEmail = newEmail;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public User getUser() {
        return user;
    }

    public String getNewEmail() {
        return newEmail;
    }
}
