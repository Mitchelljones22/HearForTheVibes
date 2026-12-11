package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.SecureTokens;
import com.hereforthevibes.backend.common.StrongPassword;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ResetPasswordRequest(
        // Checked before any database lookup: anything that isn't a well-formed token is rejected.
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank(message = "This reset link is invalid, has expired, or has already been used.")
        @Pattern(regexp = SecureTokens.FORMAT,
                message = "This reset link is invalid, has expired, or has already been used.")
        String token,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @StrongPassword
        String password
) {
    @Override
    public String toString() {
        return "ResetPasswordRequest[redacted]";
    }
}
