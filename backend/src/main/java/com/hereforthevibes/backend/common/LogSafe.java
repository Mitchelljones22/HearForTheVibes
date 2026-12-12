package com.hereforthevibes.backend.common;

import java.util.Locale;

/** Helpers for putting values a user typed into log lines safely. */
public final class LogSafe {
    private static final int MAX_DOMAIN_LENGTH = 64;

    private LogSafe() {
    }

    /**
     * An email cut down to its first character and its domain, like "z***@gmail.com": enough
     * to notice many failed sign-ins for one account without storing the address. Anything
     * but plain letters, digits, dots and dashes is dropped from the domain, so a crafted
     * email can't add fake lines to the log.
     */
    public static String maskEmail(String email) {
        if (email == null) return "(none)";
        String trimmed = email.strip();
        int at = trimmed.lastIndexOf('@');
        if (at < 1) return "(not an email)";
        char first = trimmed.charAt(0);
        String start = first < 128 && Character.isLetterOrDigit(first) ? String.valueOf(first) : "*";
        String domain = trimmed.substring(at + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.-]", "");
        if (domain.length() > MAX_DOMAIN_LENGTH) domain = domain.substring(0, MAX_DOMAIN_LENGTH);
        return start + "***@" + domain;
    }
}
