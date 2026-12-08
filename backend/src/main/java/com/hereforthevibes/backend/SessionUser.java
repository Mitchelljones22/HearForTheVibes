package com.hereforthevibes.backend;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** Reads the logged-in user's ID from the server-side session that SessionController sets at login. */
final class SessionUser {
    private SessionUser() {
    }

    /** The logged-in user's ID, or null when nobody is logged in. Never creates a session. */
    static Long id(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object userId = session == null ? null : session.getAttribute(SessionController.USER_ID);
        return userId instanceof Long id ? id : null;
    }
}
