package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.notification.NotificationSettings;

/**
 * The profile page's data, built field by field from the user, so nothing else on the entity
 * (the password hash, or anything added to it later) can reach the browser.
 * Matches UserProfile in frontend/src/types/profile.ts.
 *
 * @param memberSince         YYYY-MM-DD, or null for accounts created before this was recorded
 * @param passwordLastChanged YYYY-MM-DD, or null for accounts created before this was recorded
 * @param pendingEmail        a requested new email that hasn't been confirmed yet, or null
 */
public record ProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String memberSince,
        String passwordLastChanged,
        String pendingEmail,
        NotificationSettings notifications
) {
}
