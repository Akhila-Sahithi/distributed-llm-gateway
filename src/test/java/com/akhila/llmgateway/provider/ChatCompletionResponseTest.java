package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ChatCompletionResponseTest {

    @Test
    void shouldAllowMissingTokenUsage() {
        var response = new ChatCompletionResponse(
                "Hello",
                "provider-model",
                Optional.empty());

        assertTrue(response.usage().isEmpty());
    }

    @Test
    void shouldAcceptTokenUsage() {
        var usage = new TokenUsage(10, 20, 30);
        var response = new ChatCompletionResponse(
                "Hello",
                "provider-model",
                Optional.of(usage));

        assertEquals(usage, response.usage().orElseThrow());
    }

    @Test
    void shouldRejectBlankModel() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ChatCompletionResponse("Hello", " ", Optional.empty()));
    }
}
