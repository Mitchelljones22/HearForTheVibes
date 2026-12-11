package com.hereforthevibes.backend.profile;

import java.util.Map;

/** The new email or phone number belongs to another account. */
public class ProfileConflictException extends RuntimeException {
    private final Map<String, String> errors;

    public ProfileConflictException(Map<String, String> errors) {
        super("Profile conflicts with another account.");
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
