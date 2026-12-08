package com.akhila.llmgateway.provider.exception;

import java.time.Duration;

public class RetryableProviderException extends ProviderException {

    private final Duration retryAfter;

    public RetryableProviderException(
            String message,
            String provider,
            Integer statusCode,
            Duration retryAfter,
            Throwable cause) {
        super(message, provider, statusCode, cause);
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
