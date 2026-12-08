package com.hereforthevibes.backend.password;

/** The current password entered to confirm a change doesn't match the account. */
public class IncorrectPasswordException extends RuntimeException {
    public IncorrectPasswordException() {
        super("Current password is incorrect.");
    }
}
