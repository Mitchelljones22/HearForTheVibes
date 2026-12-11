package com.hereforthevibes.backend.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = "email"),
                @UniqueConstraint(columnNames = "phone_number")
        }
)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(columnDefinition = "text")
    private String firstName;

    @Column(columnDefinition = "text")
    private String lastName;

    @Column(nullable = false, unique = true, columnDefinition = "text")
    private String email;

    @Column(nullable = false)
    @JsonIgnore
    private String passwordHash;

    @Column(unique = true)
    private String phoneNumber;

    // When the password was last set. Logged-in sessions remember this value and stop
    // working once it changes, which signs out every other device after a password change.
    // Null for accounts created before this column existed.
    @JsonIgnore
    private Instant passwordChangedAt;

    // When the account was created. Null for accounts created before this column existed,
    // which the profile shows as unknown rather than guessing. Set once by the constructor;
    // updatable = false keeps any later save from changing it.
    @Column(updatable = false)
    private Instant createdAt;

    public User() {
    }

    public User(String firstName, String lastName, String email,
                String passwordHash, String phoneNumber) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.phoneNumber = phoneNumber;
        this.passwordChangedAt = now();
        this.createdAt = this.passwordChangedAt;
    }

    public Long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    /** Replaces the password hash and records the time, which ends the user's other sessions. */
    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.passwordChangedAt = now();
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    // Millisecond precision survives the round trip through PostgreSQL unchanged,
    // so the value stored in a session compares equal to the value read back later.
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
