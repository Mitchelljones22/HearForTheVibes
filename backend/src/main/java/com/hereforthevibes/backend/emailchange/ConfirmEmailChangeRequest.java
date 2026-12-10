package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.common.SecureTokens;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ConfirmEmailChangeRequest(
        // Checked before any database lookup: anything that isn't a well-formed token is rejected.
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank
        @Pattern(regexp = SecureTokens.FORMAT)
        String token
) {
    @Override
    public String toString() {
        return "ConfirmEmailChangeRequest[redacted]";
    }
}
