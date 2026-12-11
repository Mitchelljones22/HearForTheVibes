package com.hereforthevibes.backend.profile;

/** The email is changing but no current password was sent. Not counted as a wrong guess. */
public class CurrentPasswordRequiredException extends RuntimeException {
    public CurrentPasswordRequiredException() {
        super("Enter your current password to change your email.");
    }
}
