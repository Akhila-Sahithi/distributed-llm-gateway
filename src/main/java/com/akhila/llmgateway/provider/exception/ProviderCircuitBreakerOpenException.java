
package com.akhila.llmgateway.provider.exception;

public class ProviderCircuitBreakerOpenException extends RuntimeException {

    private final String provider;

    public ProviderCircuitBreakerOpenException(String provider) {
        super("Circuit breaker is open for provider: " + provider);
        this.provider = provider;
    }

    public String getProvider() {
        return provider;
    }
}
