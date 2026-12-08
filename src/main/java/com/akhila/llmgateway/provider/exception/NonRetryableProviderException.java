package com.akhila.llmgateway.provider.exception;

public class NonRetryableProviderException extends ProviderException {

    public NonRetryableProviderException(
            String message,
            String provider,
            Integer statusCode,
            Throwable cause) {
        super(message, provider, statusCode, cause);
    }
}
