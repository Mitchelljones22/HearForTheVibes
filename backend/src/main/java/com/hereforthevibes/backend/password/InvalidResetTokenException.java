package com.hereforthevibes.backend.password;

/** The reset link's token doesn't exist, has expired, or was already used or cancelled. */
public class InvalidResetTokenException extends RuntimeException {
    public InvalidResetTokenException() {
        super("This reset link is invalid, has expired, or has already been used.");
    }
}
