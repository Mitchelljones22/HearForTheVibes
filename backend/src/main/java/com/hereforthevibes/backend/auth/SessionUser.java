package com.hereforthevibes.backend.auth;

import com.hereforthevibes.backend.user.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.util.Objects;

/**
 * The one place that knows what a login session holds: the user's ID, and the time their
 * password was last changed when they logged in. SessionValidationInterceptor compares that
 * time with the database on every request, so changing the password ends every other session.
 */
public final class SessionUser {
    private static final String PASSWORD_CHANGED_AT = "passwordChangedAt";
    private static final String FAILED_PASSWORD_CHECKS = "failedPasswordChecks";

    private SessionUser() {
    }

    /** The logged-in user's ID, or null when nobody is logged in. Never creates a session. */
    public static Long id(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object userId = session == null ? null : session.getAttribute(SessionController.USER_ID);
        return userId instanceof Long id ? id : null;
    }

    /**
     * Logs the user in on a brand-new session. Any existing session is thrown away first,
     * so a session ID planted before login can't be reused after it (session fixation).
     */
    public static void start(HttpServletRequest request, User user) {
        HttpSession existing = request.getSession(false);
        if (existing != null) existing.invalidate();
        HttpSession session = request.getSession(true);
        session.setAttribute(SessionController.USER_ID, user.getId());
        session.setAttribute(PASSWORD_CHANGED_AT, user.getPasswordChangedAt());
    }

    /**
     * Keeps the current session signed in after its own user changed the password, under a
     * new session ID. Every other session for that user stops matching and is ended.
     */
    public static void refreshAfterPasswordChange(HttpServletRequest request, User user) {
        request.changeSessionId();
        request.getSession(false).setAttribute(PASSWORD_CHANGED_AT, user.getPasswordChangedAt());
    }

    /** False once the user's password has changed since this session logged in. */
    public static boolean isCurrent(HttpSession session, User user) {
        return Objects.equals(session.getAttribute(PASSWORD_CHANGED_AT), user.getPasswordChangedAt());
    }

    /**
     * Counts wrong current-password entries on this session and returns the new total.
     * Kept per session, so someone holding a stolen session can't keep guessing: they get
     * signed out, and signing back in needs the password they don't have.
     */
    public static int recordFailedPasswordCheck(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        int failures = session.getAttribute(FAILED_PASSWORD_CHECKS) instanceof Integer count ? count + 1 : 1;
        session.setAttribute(FAILED_PASSWORD_CHECKS, failures);
        return failures;
    }

    public static void clearFailedPasswordChecks(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.removeAttribute(FAILED_PASSWORD_CHECKS);
    }

    /** Ends the current session, if there is one. */
    public static void end(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}
