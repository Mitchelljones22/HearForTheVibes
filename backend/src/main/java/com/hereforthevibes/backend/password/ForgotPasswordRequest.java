package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.EmailAddress;
import jakarta.validation.constraints.NotBlank;

import java.util.Locale;

public record ForgotPasswordRequest(
        @NotBlank(message = "Email address is required.")
        @EmailAddress
        String email
) {
    public ForgotPasswordRequest {
        // Registration stores emails trimmed and lowercased, so match that here.
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return "ForgotPasswordRequest[redacted]";
    }
}
