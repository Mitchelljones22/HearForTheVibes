package com.hereforthevibes.backend.password;

/** The new password is the same as the account's current password. */
public class SamePasswordException extends RuntimeException {
    public SamePasswordException() {
        super("Choose a password different from your current one.");
    }
}
