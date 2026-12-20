
package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.*;

import com.akhila.llmgateway.provider.config.ProviderCircuitBreakerProperties;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.provider.exception.ProviderCircuitBreakerOpenException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProviderCircuitBreakerTest {

    private MutableClock clock;
    private ProviderCircuitBreaker breaker;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-21T00:00:00Z"));

        breaker = new ProviderCircuitBreaker(
                new ProviderCircuitBreakerProperties(
                        3,
                        Duration.ofSeconds(30),
                        2),
                clock);
    }

    @Test
    void shouldStartClosed() {
        assertEquals(
                ProviderCircuitBreaker.State.CLOSED,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldRemainClosedBelowFailureThreshold() {
        for (int i = 0; i < 2; i++) {
            assertThrows(
                    RetryableProviderException.class,
                    () -> breaker.execute("provider-a", () -> {
                        throw retryableFailure();
                    }));
        }

        assertEquals(
                ProviderCircuitBreaker.State.CLOSED,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldOpenAfterFailureThreshold() {
        failTimes(3);

        assertEquals(
                ProviderCircuitBreaker.State.OPEN,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldRejectRequestsWhileOpenWithoutExecutingOperation() {
        failTimes(3);

        AtomicInteger calls = new AtomicInteger();

        assertThrows(
                ProviderCircuitBreakerOpenException.class,
                () -> breaker.execute("provider-a", () -> {
                    calls.incrementAndGet();
                    return "response";
                }));

        assertEquals(0, calls.get());
    }

    @Test
    void shouldTransitionToHalfOpenAfterWaitDuration() {
        failTimes(3);

        clock.advance(Duration.ofSeconds(30));

        breaker.execute("provider-a", () -> "response");

        assertEquals(
                ProviderCircuitBreaker.State.HALF_OPEN,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldCloseAfterRequiredSuccessfulHalfOpenProbes() {
        failTimes(3);

        clock.advance(Duration.ofSeconds(30));

        breaker.execute("provider-a", () -> "first");
        assertEquals(
                ProviderCircuitBreaker.State.HALF_OPEN,
                breaker.getState("provider-a"));

        breaker.execute("provider-a", () -> "second");

        assertEquals(
                ProviderCircuitBreaker.State.CLOSED,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldReopenWhenHalfOpenProbeFails() {
        failTimes(3);

        clock.advance(Duration.ofSeconds(30));

        assertThrows(
                RetryableProviderException.class,
                () -> breaker.execute("provider-a", () -> {
                    throw retryableFailure();
                }));

        assertEquals(
                ProviderCircuitBreaker.State.OPEN,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldKeepDifferentProviderCircuitsIndependent() {
        failTimes(3);

        assertEquals(
                ProviderCircuitBreaker.State.OPEN,
                breaker.getState("provider-a"));

        assertEquals(
                ProviderCircuitBreaker.State.CLOSED,
                breaker.getState("provider-b"));

        assertEquals(
                "healthy",
                breaker.execute("provider-b", () -> "healthy"));
    }

    @Test
    void shouldNotTripCircuitForNonRetryableProviderFailure() {
        assertThrows(
                NonRetryableProviderException.class,
                () -> breaker.execute("provider-a", () -> {
                    throw new NonRetryableProviderException(
                            "Invalid request",
                            "provider-a",
                            400,
                            null);
                }));

        assertEquals(
                ProviderCircuitBreaker.State.CLOSED,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldLimitConcurrentHalfOpenProbes() throws Exception {
        failTimes(3);
        clock.advance(Duration.ofSeconds(30));

        CountDownLatch firstProbeStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstProbe = new CountDownLatch(1);

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try {
            Future<String> firstProbe = executor.submit(() -> breaker.execute("provider-a", () -> {
                firstProbeStarted.countDown();

                try {
                    if (!releaseFirstProbe.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Probe timed out");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }

                return "recovered";
            }));

            assertTrue(firstProbeStarted.await(5, TimeUnit.SECONDS));

            // First probe occupies one of the two permitted slots.
            assertEquals(
                    ProviderCircuitBreaker.State.HALF_OPEN,
                    breaker.getState("provider-a"));

            breaker.execute("provider-a", () -> "second probe");

            // Both probes were admitted, but only the second has succeeded.
            assertEquals(
                    ProviderCircuitBreaker.State.HALF_OPEN,
                    breaker.getState("provider-a"));

            // Allow the first probe to finish successfully.
            releaseFirstProbe.countDown();

            assertEquals("recovered", firstProbe.get(5, TimeUnit.SECONDS));

            // Both successful probes are now complete.
            assertEquals(
                    ProviderCircuitBreaker.State.CLOSED,
                    breaker.getState("provider-a"));
        } finally {
            releaseFirstProbe.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void shouldIgnoreLateSuccessFromOlderHalfOpenGeneration() throws Exception {
        failTimes(3);
        clock.advance(Duration.ofSeconds(30));

        CountDownLatch firstProbeStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstProbe = new CountDownLatch(1);

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try {
            Future<String> firstProbe = executor.submit(() -> breaker.execute("provider-a", () -> {
                firstProbeStarted.countDown();

                try {
                    if (!releaseFirstProbe.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Probe timed out");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }

                return "late success";
            }));

            assertTrue(firstProbeStarted.await(5, TimeUnit.SECONDS));

            // The second half-open probe fails and reopens the circuit.
            assertThrows(
                    RetryableProviderException.class,
                    () -> breaker.execute("provider-a", () -> {
                        throw retryableFailure();
                    }));

            assertEquals(
                    ProviderCircuitBreaker.State.OPEN,
                    breaker.getState("provider-a"));

            // The first probe now succeeds, but belongs to an older generation.
            releaseFirstProbe.countDown();

            assertEquals("late success", firstProbe.get(5, TimeUnit.SECONDS));

            assertEquals(
                    ProviderCircuitBreaker.State.OPEN,
                    breaker.getState("provider-a"));

        } finally {
            releaseFirstProbe.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void shouldNotResetConsecutiveFailuresForNonRetryableProviderFailure() {
        // Two retryable failures.
        for (int i = 0; i < 2; i++) {
            assertThrows(
                    RetryableProviderException.class,
                    () -> breaker.execute("provider-a", () -> {
                        throw retryableFailure();
                    }));
        }

        // A non-retryable failure must not reset the failure count.
        assertThrows(
                NonRetryableProviderException.class,
                () -> breaker.execute("provider-a", () -> {
                    throw new NonRetryableProviderException(
                            "Invalid request",
                            "provider-a",
                            400,
                            null);
                }));

        // The third retryable failure must open the circuit.
        assertThrows(
                RetryableProviderException.class,
                () -> breaker.execute("provider-a", () -> {
                    throw retryableFailure();
                }));

        assertEquals(
                ProviderCircuitBreaker.State.OPEN,
                breaker.getState("provider-a"));
    }

    @Test
    void shouldReleaseHalfOpenPermitForNonRetryableProviderFailure() {
        failTimes(3);
        clock.advance(Duration.ofSeconds(30));

        // A non-retryable error must not count as a successful probe.
        assertThrows(
                NonRetryableProviderException.class,
                () -> breaker.execute("provider-a", () -> {
                    throw new NonRetryableProviderException(
                            "Invalid request",
                            "provider-a",
                            400,
                            null);
                }));

        assertEquals(
                ProviderCircuitBreaker.State.HALF_OPEN,
                breaker.getState("provider-a"));

        // First successful probe.
        breaker.execute("provider-a", () -> "first");

        assertEquals(
                ProviderCircuitBreaker.State.HALF_OPEN,
                breaker.getState("provider-a"));

        // Second successful probe should still be admitted.
        breaker.execute("provider-a", () -> "second");

        assertEquals(
                ProviderCircuitBreaker.State.CLOSED,
                breaker.getState("provider-a"));
    }

    private void failTimes(int count) {
        for (int i = 0; i < count; i++) {
            assertThrows(
                    RetryableProviderException.class,
                    () -> breaker.execute("provider-a", () -> {
                        throw retryableFailure();
                    }));
        }
    }

    private RetryableProviderException retryableFailure() {
        return new RetryableProviderException(
                "Temporary provider failure",
                "provider-a",
                503,
                null,
                null);
    }

    private static class MutableClock extends Clock {

        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
