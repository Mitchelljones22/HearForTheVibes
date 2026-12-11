package com.hereforthevibes.backend.auth;

import com.hereforthevibes.backend.common.EmailAddress;
import com.hereforthevibes.backend.common.StrongPassword;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.Locale;

public record RegisterRequest(
        @NotBlank(message = "First name is required.")
        String firstName,
        @NotBlank(message = "Last name is required.")
        String lastName,
        @NotBlank(message = "Email address is required.")
        @EmailAddress
        String email,
        @NotBlank(message = "Phone number is required.")
        @Pattern(regexp = "[0-9]{10}", message = "Enter a 10-digit phone number.")
        String phone,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @StrongPassword
        String password
) {
    public RegisterRequest {
        firstName = firstName == null ? null : firstName.strip();
        lastName = lastName == null ? null : lastName.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        phone = phone == null ? null : phone.replaceAll("[\\s().-]", "");
        // Passwords must remain exactly as submitted, including spaces.
    }

    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
