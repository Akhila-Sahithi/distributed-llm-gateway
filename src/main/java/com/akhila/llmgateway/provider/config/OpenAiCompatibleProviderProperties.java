package com.akhila.llmgateway.provider.config;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.providers.openai-compatible")
public record OpenAiCompatibleProviderProperties(
        String baseUrl,
        String apiKey,
        Duration connectTimeout,
        Duration requestTimeout,
        Duration streamIdleTimeout,
        Map<String, String> models) {

    public OpenAiCompatibleProviderProperties {
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        Objects.requireNonNull(apiKey, "apiKey must not be null");
        Objects.requireNonNull(connectTimeout, "connectTimeout must not be null");
        Objects.requireNonNull(requestTimeout, "requestTimeout must not be null");
        Objects.requireNonNull(models, "models must not be null");
        Objects.requireNonNull(streamIdleTimeout, "streamIdleTimeout must not be null");

        if (streamIdleTimeout.isZero() || streamIdleTimeout.isNegative()) {
            throw new IllegalArgumentException("streamIdleTimeout must be positive");
        }

        if (baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl must not be blank");
        }

        if (connectTimeout.isZero() || connectTimeout.isNegative()) {
            throw new IllegalArgumentException("connectTimeout must be positive");
        }

        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("requestTimeout must be positive");
        }

        if (models.isEmpty()) {
            throw new IllegalArgumentException("At least one model must be configured");
        }

        models = Map.copyOf(models);
    }
}
