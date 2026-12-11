package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.StrongPassword;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank(message = "Enter your current password.")
        // Same upper limit as registration, so huge inputs can't tie up the password hasher.
        @Size(max = 1024, message = "Password must be 1024 characters or fewer.")
        String currentPassword,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @StrongPassword
        String newPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[redacted]";
    }
}
