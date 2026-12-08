package com.akhila.llmgateway.provider.exception;

public abstract class ProviderException extends RuntimeException {

    private final String provider;
    private final Integer statusCode;

    protected ProviderException(
            String message,
            String provider,
            Integer statusCode,
            Throwable cause) {
        super(message, cause);
        this.provider = provider;
        this.statusCode = statusCode;
    }

    public String getProvider() {
        return provider;
    }

    public Integer getStatusCode() {
        return statusCode;
    }
}
