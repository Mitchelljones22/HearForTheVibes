package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.common.EmailAddress;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * Body of PUT /api/profile. Only these fields can change here; anything else in the JSON
 * (an id, a password hash) has nowhere to go. Same rules and clean-up as registration.
 *
 * @param currentPassword required only when the email changes
 */
public record UpdateProfileRequest(
        @NotBlank(message = "First name is required.")
        @Size(max = 100, message = "First name must be 100 characters or fewer.")
        String firstName,
        @NotBlank(message = "Last name is required.")
        @Size(max = 100, message = "Last name must be 100 characters or fewer.")
        String lastName,
        @NotBlank(message = "Email address is required.")
        @EmailAddress
        String email,
        @NotBlank(message = "Phone number is required.")
        @Pattern(regexp = "[0-9]{10}", message = "Enter a 10-digit phone number.")
        String phone,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        // Same upper limit as registration, so huge inputs can't tie up the password hasher.
        @Size(max = 1024, message = "Password must be 1024 characters or fewer.")
        String currentPassword
) {
    public UpdateProfileRequest {
        firstName = firstName == null ? null : firstName.strip();
        lastName = lastName == null ? null : lastName.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        phone = phone == null ? null : phone.replaceAll("[\\s().-]", "");
        // The password must remain exactly as submitted, including spaces.
    }

    @Override
    public String toString() {
        return "UpdateProfileRequest[redacted]";
    }
}
