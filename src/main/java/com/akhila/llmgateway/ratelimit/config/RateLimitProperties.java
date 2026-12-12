
package com.akhila.llmgateway.ratelimit.config;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        int maxRequests,
        Duration window) {

    public RateLimitProperties {
        Objects.requireNonNull(window, "window must not be null");

        if (maxRequests < 1) {
            throw new IllegalArgumentException(
                    "maxRequests must be at least 1");
        }

        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException(
                    "window must be positive");
        }

        if (window.toMillis() < 1) {
            throw new IllegalArgumentException(
                    "window must be at least 1 millisecond");
        }
    }
}
