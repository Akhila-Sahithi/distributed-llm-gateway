package com.akhila.llmgateway.provider.config;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.providers.openai-compatible")
public record OpenAiCompatibleProviderProperties(
        String baseUrl,
        String apiKey,
        Duration timeout,
        Map<String, String> models) {

    public OpenAiCompatibleProviderProperties {
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        Objects.requireNonNull(apiKey, "apiKey must not be null");
        Objects.requireNonNull(timeout, "timeout must not be null");
        Objects.requireNonNull(models, "models must not be null");

        if (baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl must not be blank");
        }

        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }

        if (models.isEmpty()) {
            throw new IllegalArgumentException("At least one model must be configured");
        }

        models = Map.copyOf(models);
    }
}
