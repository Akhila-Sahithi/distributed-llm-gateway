
package com.akhila.llmgateway.provider;

import com.akhila.llmgateway.provider.config.ProviderRetryProperties;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class ProviderRetryExecutor {

    private final ProviderRetryProperties properties;
    private final ProviderRetrySleeper sleeper;
    private final MeterRegistry meterRegistry;

    public ProviderRetryExecutor(
            ProviderRetryProperties properties,
            ProviderRetrySleeper sleeper,
            MeterRegistry meterRegistry) {
        this.properties = Objects.requireNonNull(properties);
        this.sleeper = Objects.requireNonNull(sleeper);
        this.meterRegistry = Objects.requireNonNull(meterRegistry);
    }

    public ChatCompletionResponse complete(
            LlmProvider provider,
            ChatCompletionRequest request) {

        Objects.requireNonNull(provider);
        Objects.requireNonNull(request);

        try {
            ChatCompletionResponse response = executeWithRetries(provider, request);

            recordProviderOutcome(provider, "success");

            return response;

        } catch (RuntimeException exception) {
            recordProviderOutcome(provider, "failure");
            throw exception;
        }
    }

    private ChatCompletionResponse executeWithRetries(
            LlmProvider provider,
            ChatCompletionRequest request) {

        int attempts = 0;
        double nextBackoffMillis = properties.initialBackoff().toMillis();

        while (true) {
            attempts++;

            try {
                return provider.complete(request);
            } catch (RetryableProviderException exception) {

                if (attempts >= properties.maxAttempts()) {
                    throw exception;
                }

                Duration delay = calculateDelay(exception, nextBackoffMillis);

                try {
                    sleeper.sleep(delay);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    exception.addSuppressed(interrupted);
                    throw exception;
                }

                nextBackoffMillis = Math.min(
                        properties.maxBackoff().toMillis(),
                        nextBackoffMillis * properties.backoffMultiplier());
            }
        }
    }

    private void recordProviderOutcome(LlmProvider provider, String outcome) {
        meterRegistry.counter(
                "gateway.provider.calls",
                "provider", provider.getProviderName(),
                "outcome", outcome)
                .increment();
    }

    private Duration calculateDelay(
            RetryableProviderException exception,
            double nextBackoffMillis) {

        Duration retryAfter = exception.getRetryAfter();

        Duration delay = retryAfter != null
                && !retryAfter.isNegative()
                && !retryAfter.isZero()
                        ? retryAfter
                        : Duration.ofMillis((long) nextBackoffMillis);

        return delay.compareTo(properties.maxBackoff()) > 0
                ? properties.maxBackoff()
                : delay;
    }
}
