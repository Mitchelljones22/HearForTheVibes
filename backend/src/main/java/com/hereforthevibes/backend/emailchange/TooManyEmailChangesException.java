package com.hereforthevibes.backend.emailchange;

public class TooManyEmailChangesException extends RuntimeException {
    public TooManyEmailChangesException() {
        super("Too many email change requests. Please wait a while and try again.");
    }
}
