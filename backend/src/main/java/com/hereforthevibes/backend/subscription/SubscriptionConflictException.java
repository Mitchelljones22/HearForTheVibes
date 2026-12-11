package com.hereforthevibes.backend.subscription;

/** The user already added this bank charge as a subscription. */
public class SubscriptionConflictException extends RuntimeException {
    public SubscriptionConflictException() {
        super("You've already added this subscription.");
    }
}
