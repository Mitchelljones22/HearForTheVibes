package com.hereforthevibes.backend.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Creates the random tokens in emailed links (password reset, email confirmation) and the
 * hashes that are stored in their place, so someone who reads the database can't use a link.
 */
public final class SecureTokens {
    /** 32 random bytes in URL-safe Base64 without padding: always 43 characters. */
    public static final String FORMAT = "[A-Za-z0-9_-]{43}";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private SecureTokens() {
    }

    /** A new token with 256 bits of randomness, safe to put in a URL. */
    public static String generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return ENCODER.encodeToString(bytes);
    }

    /**
     * SHA-256 of the token, as 64 hex characters. A fast hash is enough here because the
     * token is fully random: unlike a password, there is nothing to guess.
     */
    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java runtime.", e);
        }
    }
}
