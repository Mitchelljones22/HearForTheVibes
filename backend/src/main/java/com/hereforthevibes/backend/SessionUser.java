
package com.hereforthevibes.backend;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Reads the logged-in user's ID from the server-side session.
 */
public final class SessionUser {

    private SessionUser() {
    }

    /**
     * Returns the logged-in user's ID,
     * or null when nobody is logged in.
     */
    public static Long id(HttpServletRequest request) {
        HttpSession session = request.getSession(false);

        Object userId = session == null
                ? null
                : session.getAttribute(SessionController.USER_ID);

        return userId instanceof Long id ? id : null;
    }
}
