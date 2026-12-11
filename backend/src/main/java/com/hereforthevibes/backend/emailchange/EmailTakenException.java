package com.hereforthevibes.backend.emailchange;

/** Another account started using the new email after the change was requested. */
public class EmailTakenException extends RuntimeException {
    public EmailTakenException() {
        super("Email already registered.");
    }
}
