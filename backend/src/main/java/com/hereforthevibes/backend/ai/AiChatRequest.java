package com.hereforthevibes.backend.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiChatRequest(
        @NotBlank(message = "Please enter a question.")
        @Size(max = 1000, message = "Your question cannot exceed 1000 characters.")
        String question
) {
}