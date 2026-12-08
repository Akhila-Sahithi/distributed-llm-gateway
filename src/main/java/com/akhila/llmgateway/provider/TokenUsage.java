package com.akhila.llmgateway.provider;

public record TokenUsage(
        int promptTokens,
        int completionTokens,
        int totalTokens) {

    public TokenUsage {
        if (promptTokens < 0 || completionTokens < 0 || totalTokens < 0) {
            throw new IllegalArgumentException("Token counts must not be negative");
        }

        if (totalTokens != promptTokens + completionTokens) {
            throw new IllegalArgumentException(
                    "Total tokens must equal prompt tokens plus completion tokens");
        }
    }
}
