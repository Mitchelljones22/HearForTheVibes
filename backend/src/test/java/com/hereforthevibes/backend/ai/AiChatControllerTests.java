
package com.hereforthevibes.backend.ai;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatControllerTests {

    private final Validator validator =
            Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsEmptyQuestion() {
        AiChatRequest request = new AiChatRequest("");

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void rejectsQuestionOver1000Characters() {
        AiChatRequest request =
                new AiChatRequest("a".repeat(1001));

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void acceptsValidQuestion() {
        AiChatRequest request =
                new AiChatRequest("How much do I spend on subscriptions?");

        assertTrue(validator.validate(request).isEmpty());
    }
}