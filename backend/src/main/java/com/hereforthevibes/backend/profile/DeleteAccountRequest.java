package com.hereforthevibes.backend.profile;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of DELETE /api/profile. The password is typed twice and the user ticks a box saying they
 * understand the deletion is permanent. There is deliberately no user ID here: the account to
 * delete always comes from the session.
 */
public record DeleteAccountRequest(
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank(message = "Enter your password.")
        // Same upper limit as registration, so huge inputs can't tie up the password hasher.
        @Size(max = 1024, message = "Password must be 1024 characters or fewer.")
        String password,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank(message = "Enter your password again.")
        @Size(max = 1024, message = "Password must be 1024 characters or fewer.")
        String confirmPassword,
        @NotNull(message = "Confirm that you understand this can't be undone.")
        @AssertTrue(message = "Confirm that you understand this can't be undone.")
        Boolean confirmed
) {
    public boolean passwordsMatch() {
        return password.equals(confirmPassword);
    }

    @Override
    public String toString() {
        return "DeleteAccountRequest[redacted]";
    }
}
