
package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.akhila.llmgateway.provider.config.ProviderRetryProperties;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProviderRetryExecutorTest {

    private LlmProvider provider;
    private ProviderRetrySleeper sleeper;
    private ProviderRetryExecutor executor;
    private SimpleMeterRegistry meterRegistry;
    private ChatCompletionRequest request;
    private ChatCompletionResponse response;

    @BeforeEach
    void setUp() {
        provider = mock(LlmProvider.class);
        sleeper = mock(ProviderRetrySleeper.class);
        meterRegistry = new SimpleMeterRegistry();

        request = mock(ChatCompletionRequest.class);
        response = mock(ChatCompletionResponse.class);

        when(provider.getProviderName()).thenReturn("test-provider");

        executor = new ProviderRetryExecutor(
                new ProviderRetryProperties(
                        3,
                        Duration.ofMillis(200),
                        2.0,
                        Duration.ofSeconds(2)),
                sleeper,
                meterRegistry);
    }

    @Test
    void shouldRetryAndSucceedAfterTransientFailure() throws Exception {
        when(provider.complete(request))
                .thenThrow(retryableException(null))
                .thenReturn(response);

        ChatCompletionResponse actual = executor.complete(provider, request);

        assertSame(response, actual);
        verify(provider, times(2)).complete(request);
        verify(sleeper).sleep(Duration.ofMillis(200));

        assertEquals(1.0, providerCounter("success").count());
        assertEquals(0.0, providerCounter("failure").count());
    }

    @Test
    void shouldStopAfterMaximumAttempts() throws Exception {
        RetryableProviderException failure = retryableException(null);

        when(provider.complete(request)).thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        RetryableProviderException.class,
                        () -> executor.complete(provider, request)));

        verify(provider, times(3)).complete(request);
        verify(sleeper, times(2)).sleep(any());

        assertEquals(0.0, providerCounter("success").count());
        assertEquals(1.0, providerCounter("failure").count());
    }

    @Test
    void shouldNotRetryNonRetryableFailure() throws Exception {
        NonRetryableProviderException failure = new NonRetryableProviderException(
                "Invalid request",
                "test-provider",
                400,
                null);

        when(provider.complete(request)).thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        NonRetryableProviderException.class,
                        () -> executor.complete(provider, request)));

        verify(provider, times(1)).complete(request);
        verifyNoInteractions(sleeper);

        assertEquals(1.0, providerCounter("failure").count());
    }

    @Test
    void shouldRespectRetryAfter() throws Exception {
        when(provider.complete(request))
                .thenThrow(retryableException(Duration.ofMillis(500)))
                .thenReturn(response);

        executor.complete(provider, request);

        verify(sleeper).sleep(Duration.ofMillis(500));
    }

    @Test
    void shouldCapRetryAfterAtMaximumBackoff() throws Exception {
        when(provider.complete(request))
                .thenThrow(retryableException(Duration.ofSeconds(10)))
                .thenReturn(response);

        executor.complete(provider, request);

        verify(sleeper).sleep(Duration.ofSeconds(2));
    }

    @Test
    void shouldUseExponentialBackoff() throws Exception {
        when(provider.complete(request))
                .thenThrow(retryableException(null))
                .thenThrow(retryableException(null))
                .thenReturn(response);

        executor.complete(provider, request);

        verify(sleeper).sleep(Duration.ofMillis(200));
        verify(sleeper).sleep(Duration.ofMillis(400));
    }

    @Test
    void shouldRestoreInterruptStatusWhenRetryWaitIsInterrupted() throws Exception {
        RetryableProviderException failure = retryableException(null);

        when(provider.complete(request)).thenThrow(failure);
        doThrow(new InterruptedException("Retry wait interrupted"))
                .when(sleeper)
                .sleep(Duration.ofMillis(200));

        try {
            assertSame(
                    failure,
                    assertThrows(
                            RetryableProviderException.class,
                            () -> executor.complete(provider, request)));

            assertTrue(Thread.currentThread().isInterrupted());
            assertEquals(1, failure.getSuppressed().length);
            verify(provider, times(1)).complete(request);
            verify(sleeper).sleep(Duration.ofMillis(200));

            assertEquals(1.0, providerCounter("failure").count());
        } finally {
            Thread.interrupted();
        }
    }

    private io.micrometer.core.instrument.Counter providerCounter(String outcome) {
        return meterRegistry.counter(
                "gateway.provider.calls",
                "provider", "test-provider",
                "outcome", outcome);
    }

    private RetryableProviderException retryableException(Duration retryAfter) {
        return new RetryableProviderException(
                "Temporary provider failure",
                "test-provider",
                503,
                retryAfter,
                null);
    }
}
