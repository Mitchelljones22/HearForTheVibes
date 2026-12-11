package com.hereforthevibes.backend.emailchange;

/** Events published inside the transaction and emailed after it commits (see EmailChangeNotifier). */
final class EmailChangeEvents {
    private EmailChangeEvents() {
    }

    /** Holds the only copy of the raw token, so toString leaves it and the addresses out of logs. */
    record Requested(Long userId, String firstName, String currentEmail, String newEmail, String token) {
        @Override
        public String toString() {
            return "EmailChangeRequested[userId=" + userId + "]";
        }
    }

    record Confirmed(Long userId, String firstName, String oldEmail, String newEmail) {
        @Override
        public String toString() {
            return "EmailChangeConfirmed[userId=" + userId + "]";
        }
    }
}
