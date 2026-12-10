
package com.akhila.llmgateway.api.dto.request;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatCompletionApiRequestTest {

    private Validator validator;

    @BeforeEach
    void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void shouldAcceptValidRequest() {
        var request = new ChatCompletionApiRequest(
                "mock-model",
                List.of(new ChatCompletionApiRequest.Message(
                        ChatCompletionApiRequest.Role.user, "Hello")),
                0.7,
                100,
                false);

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectBlankModel() {
        var request = new ChatCompletionApiRequest(
                " ",
                List.of(new ChatCompletionApiRequest.Message(
                        ChatCompletionApiRequest.Role.user, "Hello")),
                null, null, false);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectEmptyMessages() {
        var request = new ChatCompletionApiRequest(
                "mock-model", List.of(), null, null, false);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectBlankMessageContent() {
        var request = new ChatCompletionApiRequest(
                "mock-model",
                List.of(new ChatCompletionApiRequest.Message(
                        ChatCompletionApiRequest.Role.user, "   ")),
                null, null, false);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectTemperatureOutsideRange() {
        var request = new ChatCompletionApiRequest(
                "mock-model",
                List.of(new ChatCompletionApiRequest.Message(
                        ChatCompletionApiRequest.Role.user, "Hello")),
                2.5, null, false);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectNonPositiveMaxTokens() {
        var request = new ChatCompletionApiRequest(
                "mock-model",
                List.of(new ChatCompletionApiRequest.Message(
                        ChatCompletionApiRequest.Role.user, "Hello")),
                null, 0, false);

        assertFalse(validator.validate(request).isEmpty());
    }
}
