package com.akhila.llmgateway.provider.exception;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class ProviderExceptionTest {

    @Test
    void shouldExposeRetryableExceptionMetadata() {
        var cause = new RuntimeException("Rate limited");
        var exception = new RetryableProviderException(
                "Provider rate limit",
                "openai",
                429,
                Duration.ofSeconds(5),
                cause);

        assertEquals("openai", exception.getProvider());
        assertEquals(429, exception.getStatusCode());
        assertEquals(Duration.ofSeconds(5), exception.getRetryAfter());
        assertSame(cause, exception.getCause());
    }

    @Test
    void shouldExposeNonRetryableExceptionMetadata() {
        var exception = new NonRetryableProviderException(
                "Invalid API key",
                "openai",
                401,
                null);

        assertEquals("openai", exception.getProvider());
        assertEquals(401, exception.getStatusCode());
    }
}
