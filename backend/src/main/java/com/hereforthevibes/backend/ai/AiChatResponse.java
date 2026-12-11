package com.hereforthevibes.backend.ai;

public record AiChatResponse(
        String answer,
        boolean aiGenerated
) {
}