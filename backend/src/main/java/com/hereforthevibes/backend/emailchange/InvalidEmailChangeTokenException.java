package com.hereforthevibes.backend.emailchange;

/** The confirmation link is unknown, expired, already used, or replaced by a newer one. */
public class InvalidEmailChangeTokenException extends RuntimeException {
    public InvalidEmailChangeTokenException() {
        super("This confirmation link is invalid, has expired, or has already been used.");
    }
}
