
package com.akhila.llmgateway.provider.config;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.providers.circuit-breaker")
public record ProviderCircuitBreakerProperties(
        int failureThreshold,
        Duration waitDuration,
        int halfOpenPermittedCalls) {

    public ProviderCircuitBreakerProperties {
        Objects.requireNonNull(waitDuration, "waitDuration must not be null");

        if (failureThreshold < 1) {
            throw new IllegalArgumentException(
                    "failureThreshold must be at least 1");
        }

        if (waitDuration.isNegative() || waitDuration.isZero()) {
            throw new IllegalArgumentException(
                    "waitDuration must be positive");
        }

        if (halfOpenPermittedCalls < 1) {
            throw new IllegalArgumentException(
                    "halfOpenPermittedCalls must be at least 1");
        }
    }
}
