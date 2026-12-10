package com.hereforthevibes.backend.plaid;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sent by the frontend after Plaid Link succeeds. */
public record LinkBankRequest(
        @NotBlank(message = "Missing public token.") String publicToken,
        @Size(max = 200) String institutionName
) {
}
