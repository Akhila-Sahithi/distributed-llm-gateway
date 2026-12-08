package com.akhila.llmgateway.provider;

import java.util.List;
import java.util.Objects;

public record ChatCompletionRequest(
        String model,
        List<ChatMessage> messages,
        Double temperature,
        Integer maxTokens) {

    public ChatCompletionRequest {
        Objects.requireNonNull(model, "model must not be null");
        Objects.requireNonNull(messages, "messages must not be null");

        if (model.isBlank()) {
            throw new IllegalArgumentException("Model must not be blank");
        }

        if (messages.isEmpty()) {
            throw new IllegalArgumentException("Messages must not be empty");
        }

        messages = List.copyOf(messages);

        if (temperature != null && (!Double.isFinite(temperature) || temperature < 0 || temperature > 2)) {
            throw new IllegalArgumentException("Temperature must be between 0 and 2");
        }

        if (maxTokens != null && maxTokens <= 0) {
            throw new IllegalArgumentException("maxTokens must be positive");
        }
    }
}
