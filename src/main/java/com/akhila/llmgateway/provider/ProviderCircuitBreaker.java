
package com.akhila.llmgateway.provider;

import com.akhila.llmgateway.provider.config.ProviderCircuitBreakerProperties;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.provider.exception.ProviderCircuitBreakerOpenException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ProviderCircuitBreaker {

    public enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final ProviderCircuitBreakerProperties properties;
    private final Clock clock;

    private final ConcurrentMap<String, Circuit> circuits = new ConcurrentHashMap<>();

    @Autowired
    public ProviderCircuitBreaker(ProviderCircuitBreakerProperties properties) {
        this(properties, Clock.systemUTC());
    }

    ProviderCircuitBreaker(
            ProviderCircuitBreakerProperties properties,
            Clock clock) {
        this.properties = Objects.requireNonNull(properties);
        this.clock = Objects.requireNonNull(clock);
    }

    public <T> T execute(String provider, Supplier<T> operation) {
        Objects.requireNonNull(provider, "provider must not be null");
        Objects.requireNonNull(operation, "operation must not be null");

        Circuit circuit = circuits.computeIfAbsent(
                provider,
                ignored -> new Circuit());

        Permit permit = circuit.acquire(provider);

        try {
            T result = operation.get();
            circuit.recordSuccess(permit);
            return result;

        } catch (RetryableProviderException exception) {
            circuit.recordFailure(permit);
            throw exception;

        } catch (NonRetryableProviderException exception) {
            circuit.releaseWithoutOutcome(permit);
            throw exception;

        } catch (RuntimeException exception) {
            circuit.releaseWithoutOutcome(permit);
            throw exception;
        }
    }

    public State getState(String provider) {
        Circuit circuit = circuits.get(provider);
        return circuit == null ? State.CLOSED : circuit.getState();
    }

    private record Permit(long generation, boolean halfOpen) {
    }

    private class Circuit {

        private State state = State.CLOSED;
        private int consecutiveFailures;
        private int halfOpenInFlight;
        private int halfOpenSuccesses;
        private long openedAtMillis;
        private long generation;

        synchronized Permit acquire(String provider) {
            if (state == State.OPEN) {
                long elapsed = clock.millis() - openedAtMillis;

                if (elapsed < properties.waitDuration().toMillis()) {
                    throw new ProviderCircuitBreakerOpenException(provider);
                }

                state = State.HALF_OPEN;
                generation++;
                halfOpenInFlight = 0;
                halfOpenSuccesses = 0;
            }

            if (state == State.HALF_OPEN) {
                int permitted = properties.halfOpenPermittedCalls();

                if (halfOpenInFlight + halfOpenSuccesses >= permitted) {
                    throw new ProviderCircuitBreakerOpenException(provider);
                }

                halfOpenInFlight++;
                return new Permit(generation, true);
            }

            return new Permit(generation, false);
        }

        synchronized void recordSuccess(Permit permit) {
            if (permit.generation() != generation) {
                return;
            }

            if (permit.halfOpen()) {
                if (state != State.HALF_OPEN) {
                    return;
                }

                halfOpenInFlight--;
                halfOpenSuccesses++;

                if (halfOpenSuccesses >= properties.halfOpenPermittedCalls()) {
                    state = State.CLOSED;
                    generation++;
                    consecutiveFailures = 0;
                    halfOpenInFlight = 0;
                    halfOpenSuccesses = 0;
                }

                return;
            }

            if (state == State.CLOSED) {
                consecutiveFailures = 0;
            }
        }

        synchronized void recordFailure(Permit permit) {
            if (permit.generation() != generation) {
                return;
            }

            if (permit.halfOpen()) {
                if (state == State.HALF_OPEN) {
                    open();
                }
                return;
            }

            if (state != State.CLOSED) {
                return;
            }

            consecutiveFailures++;

            if (consecutiveFailures >= properties.failureThreshold()) {
                open();
            }
        }

        synchronized void releaseWithoutOutcome(Permit permit) {
            if (permit.generation() == generation
                    && permit.halfOpen()
                    && state == State.HALF_OPEN) {
                halfOpenInFlight--;
            }
        }

        synchronized State getState() {
            return state;
        }

        private void open() {
            state = State.OPEN;
            generation++;
            openedAtMillis = clock.millis();
            halfOpenInFlight = 0;
            halfOpenSuccesses = 0;
        }
    }
}
