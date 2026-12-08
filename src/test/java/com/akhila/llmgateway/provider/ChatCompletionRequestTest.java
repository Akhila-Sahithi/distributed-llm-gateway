package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatCompletionRequestTest {

    @Test
    void shouldCreateValidRequest() {
        var request = new ChatCompletionRequest(
                "logical-model",
                List.of(new ChatMessage(ChatMessage.Role.USER, "Hello")),
                0.7,
                500);

        assertEquals("logical-model", request.model());
        assertEquals(1, request.messages().size());
        assertEquals(0.7, request.temperature());
        assertEquals(500, request.maxTokens());
    }

    @Test
    void shouldMakeMessagesImmutable() {
        var messages = new ArrayList<>(
                List.of(new ChatMessage(ChatMessage.Role.USER, "Hello")));

        var request = new ChatCompletionRequest("model", messages, null, null);
        messages.clear();

        assertEquals(1, request.messages().size());
        assertThrows(
                UnsupportedOperationException.class,
                () -> request.messages().clear());
    }

    @Test
    void shouldRejectBlankModel() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ChatCompletionRequest(" ", List.of(
                        new ChatMessage(ChatMessage.Role.USER, "Hello")), null, null));
    }

    @Test
    void shouldRejectEmptyMessages() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ChatCompletionRequest("model", List.of(), null, null));
    }

    @Test
    void shouldRejectInvalidTemperature() {
        for (double temperature : List.of(-0.1, 2.1, Double.NaN,
                Double.POSITIVE_INFINITY)) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new ChatCompletionRequest(
                            "model",
                            List.of(new ChatMessage(ChatMessage.Role.USER, "Hello")),
                            temperature,
                            null));
        }
    }

    @Test
    void shouldRejectNonPositiveMaxTokens() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ChatCompletionRequest(
                        "model",
                        List.of(new ChatMessage(ChatMessage.Role.USER, "Hello")),
                        null,
                        0));
    }
}
