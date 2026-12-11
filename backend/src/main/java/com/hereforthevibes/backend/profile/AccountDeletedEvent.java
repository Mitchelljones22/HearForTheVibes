package com.hereforthevibes.backend.profile;

import java.time.LocalDate;

/**
 * Published when an account is deleted, so a goodbye email can go to the address it had.
 *
 * @param createdOn null for accounts made before the creation date was recorded
 */
record AccountDeletedEvent(Long userId, String email, String firstName, LocalDate createdOn, LocalDate deletedOn) {
    @Override
    public String toString() {
        return "AccountDeletedEvent[userId=" + userId + "]";
    }
}
