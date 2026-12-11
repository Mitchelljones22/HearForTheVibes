package com.hereforthevibes.backend.subscription;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Body of PATCH /api/subscriptions/{id}. */
public record UpdateSubscriptionStatusRequest(
        @NotBlank(message = "Pick a status.")
        @Pattern(regexp = "active|paused|cancelled", message = "Pick a status.")
        String status
) {
}
