package com.akhila.llmgateway.provider;

import java.util.Objects;
import java.util.Optional;

public record ChatCompletionResponse(
        String content,
        String model,
        Optional<TokenUsage> usage) {

    public ChatCompletionResponse {
        Objects.requireNonNull(content, "content must not be null");
        Objects.requireNonNull(model, "model must not be null");
        if (model.isBlank()) {
            throw new IllegalArgumentException("Model must not be blank");
        }
        Objects.requireNonNull(usage, "usage must not be null");
    }
}
