package com.hereforthevibes.backend.password;

/** Published when an account's password changes, so the owner can be told by email. */
record PasswordChangedEvent(Long userId, String email, String firstName) {
    @Override
    public String toString() {
        return "PasswordChangedEvent[userId=" + userId + "]";
    }
}
