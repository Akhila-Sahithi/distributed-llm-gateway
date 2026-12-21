
package com.akhila.llmgateway.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import com.akhila.llmgateway.api.dto.request.ChatCompletionApiRequest;
import com.akhila.llmgateway.api.dto.response.ChatCompletionApiResponse;
import com.akhila.llmgateway.provider.*;
import com.akhila.llmgateway.provider.config.ProviderRetryProperties;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.akhila.llmgateway.provider.config.ProviderCircuitBreakerProperties;

class ChatCompletionServiceTest {

        private LlmProvider provider;
        private ProviderRegistry registry;
        private ChatCompletionService service;
        private SimpleMeterRegistry meterRegistry;

        @BeforeEach
        void setUp() {
                provider = mock(LlmProvider.class);
                registry = new ProviderRegistry(List.of(provider));
                meterRegistry = new SimpleMeterRegistry();

                ProviderRetryProperties retryProperties = new ProviderRetryProperties(
                                1,
                                Duration.ZERO,
                                2.0,
                                Duration.ZERO);

                ProviderRetryExecutor retryExecutor = new ProviderRetryExecutor(
                                retryProperties,
                                new ProviderRetrySleeper(),
                                meterRegistry);

                ProviderCircuitBreaker circuitBreaker = new ProviderCircuitBreaker(
                                new ProviderCircuitBreakerProperties(
                                                3,
                                                Duration.ofSeconds(30),
                                                2));
                service = new ChatCompletionService(
                                registry,
                                retryExecutor,
                                circuitBreaker,
                                meterRegistry);

                when(provider.resolveModel("test-model"))
                                .thenReturn("provider-test-model");

                when(provider.resolveModel("unknown-model"))
                                .thenThrow(new IllegalArgumentException("Unsupported model"));

                when(provider.getProviderName()).thenReturn("test-provider");
        }

        @Test
        void shouldCompleteRequestAndMapResponse() {
                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenReturn(new ChatCompletionResponse(
                                                "Hello from the provider",
                                                "provider-test-model",
                                                Optional.empty()));

                ChatCompletionApiResponse response = service.complete(createRequest(false));

                assertEquals("chat.completion", response.object());
                assertEquals("test-model", response.model());
                assertTrue(response.id().startsWith("chatcmpl-"));
                assertEquals(1, response.choices().size());
                assertEquals("assistant", response.choices().getFirst().message().role());
                assertEquals(
                                "Hello from the provider",
                                response.choices().getFirst().message().content());
                assertEquals("stop", response.choices().getFirst().finishReason());
                assertNull(response.usage());

                verify(provider).complete(any(ChatCompletionRequest.class));

                assertEquals(
                                1.0,
                                meterRegistry.counter(
                                                "gateway.chat.requests",
                                                "outcome", "success").count());
        }

        @Test
        void shouldMapTokenUsage() {
                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenReturn(new ChatCompletionResponse(
                                                "Hello",
                                                "provider-test-model",
                                                Optional.of(new TokenUsage(10, 20, 30))));

                ChatCompletionApiResponse response = service.complete(createRequest(false));

                assertNotNull(response.usage());
                assertEquals(10, response.usage().promptTokens());
                assertEquals(20, response.usage().completionTokens());
                assertEquals(30, response.usage().totalTokens());
        }

        @Test
        void shouldPassRequestParametersToProvider() {
                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenReturn(new ChatCompletionResponse(
                                                "Hello",
                                                "provider-test-model",
                                                Optional.empty()));

                service.complete(new ChatCompletionApiRequest(
                                "test-model",
                                List.of(new ChatCompletionApiRequest.Message(
                                                ChatCompletionApiRequest.Role.user,
                                                "Explain Java")),
                                0.7,
                                200,
                                false));

                var captor = org.mockito.ArgumentCaptor.forClass(
                                ChatCompletionRequest.class);

                verify(provider).complete(captor.capture());

                ChatCompletionRequest actual = captor.getValue();

                assertEquals("test-model", actual.model());
                assertEquals(ChatMessage.Role.USER, actual.messages().getFirst().role());
                assertEquals("Explain Java", actual.messages().getFirst().content());
                assertEquals(0.7, actual.temperature());
                assertEquals(200, actual.maxTokens());
        }

        @Test
        void shouldRejectStreamingRequestAndRecordFailure() {
                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.complete(createRequest(true)));

                verify(provider, never()).complete(any());

                assertEquals(
                                1.0,
                                meterRegistry.counter(
                                                "gateway.chat.requests",
                                                "outcome", "failure").count());
        }

        @Test
        void shouldRejectUnsupportedModelAndRecordFailure() {
                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.complete(new ChatCompletionApiRequest(
                                                "unknown-model",
                                                List.of(new ChatCompletionApiRequest.Message(
                                                                ChatCompletionApiRequest.Role.user,
                                                                "Hello")),
                                                null,
                                                null,
                                                false)));

                verify(provider, never()).complete(any());

                assertEquals(
                                1.0,
                                meterRegistry.counter(
                                                "gateway.chat.requests",
                                                "outcome", "failure").count());
        }

        @Test
        void shouldPropagateProviderExceptionAndRecordFailure() {
                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenThrow(new NonRetryableProviderException(
                                                "Provider failed",
                                                "mock",
                                                400,
                                                null));

                assertThrows(
                                NonRetryableProviderException.class,
                                () -> service.complete(createRequest(false)));

                assertEquals(
                                1.0,
                                meterRegistry.counter(
                                                "gateway.chat.requests",
                                                "outcome", "failure").count());
        }

        @Test
        void shouldRecordRequestDuration() {
                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenReturn(new ChatCompletionResponse(
                                                "Hello",
                                                "provider-test-model",
                                                Optional.empty()));

                service.complete(createRequest(false));

                assertEquals(
                                1,
                                meterRegistry.timer("gateway.chat.duration").count());

                assertTrue(
                                meterRegistry.timer("gateway.chat.duration")
                                                .totalTime(java.util.concurrent.TimeUnit.NANOSECONDS) >= 0);
        }

        @Test
        void shouldPropagateLastRetryableFailureWhenAllProvidersFail() {
                LlmProvider fallbackProvider = mock(LlmProvider.class);

                when(fallbackProvider.resolveModel("test-model"))
                                .thenReturn("fallback-test-model");
                when(fallbackProvider.getProviderName())
                                .thenReturn("fallback-provider");

                ProviderRegistry multiProviderRegistry = new ProviderRegistry(List.of(provider, fallbackProvider));

                ChatCompletionService failoverService = new ChatCompletionService(
                                multiProviderRegistry,
                                new ProviderRetryExecutor(
                                                new ProviderRetryProperties(1, Duration.ZERO, 2.0, Duration.ZERO),
                                                new ProviderRetrySleeper(),
                                                meterRegistry),
                                new ProviderCircuitBreaker(
                                                new ProviderCircuitBreakerProperties(3, Duration.ofSeconds(30), 2)),
                                meterRegistry);

                RetryableProviderException primaryFailure = new RetryableProviderException(
                                "Primary unavailable", "test-provider", 503, Duration.ZERO, null);

                RetryableProviderException fallbackFailure = new RetryableProviderException(
                                "Fallback unavailable", "fallback-provider", 503, Duration.ZERO, null);

                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenThrow(primaryFailure);

                when(fallbackProvider.complete(any(ChatCompletionRequest.class)))
                                .thenThrow(fallbackFailure);

                RuntimeException thrown = assertThrows(
                                RuntimeException.class,
                                () -> failoverService.complete(createRequest(false)));

                assertSame(fallbackFailure, thrown);

                verify(provider).complete(any(ChatCompletionRequest.class));
                verify(fallbackProvider).complete(any(ChatCompletionRequest.class));
        }

        @Test
        void shouldNotFailoverWhenPrimaryFailsNonRetryably() {
                LlmProvider fallbackProvider = mock(LlmProvider.class);

                when(fallbackProvider.resolveModel("test-model"))
                                .thenReturn("fallback-test-model");
                when(fallbackProvider.getProviderName())
                                .thenReturn("fallback-provider");

                ProviderRegistry multiProviderRegistry = new ProviderRegistry(List.of(provider, fallbackProvider));

                ChatCompletionService failoverService = new ChatCompletionService(
                                multiProviderRegistry,
                                new ProviderRetryExecutor(
                                                new ProviderRetryProperties(1, Duration.ZERO, 2.0, Duration.ZERO),
                                                new ProviderRetrySleeper(),
                                                meterRegistry),
                                new ProviderCircuitBreaker(
                                                new ProviderCircuitBreakerProperties(3, Duration.ofSeconds(30), 2)),
                                meterRegistry);

                when(provider.complete(any(ChatCompletionRequest.class)))
                                .thenThrow(new NonRetryableProviderException(
                                                "Invalid request", "test-provider", 400, null));

                assertThrows(
                                NonRetryableProviderException.class,
                                () -> failoverService.complete(createRequest(false)));

                verify(provider).complete(any(ChatCompletionRequest.class));
                verify(fallbackProvider, never()).complete(any(ChatCompletionRequest.class));
        }

        @Test
        void shouldFailoverWhenPrimaryCircuitBreakerIsOpen() {
                LlmProvider fallbackProvider = mock(LlmProvider.class);

                when(fallbackProvider.resolveModel("test-model"))
                                .thenReturn("fallback-test-model");
                when(fallbackProvider.getProviderName())
                                .thenReturn("fallback-provider");

                ProviderRegistry multiProviderRegistry = new ProviderRegistry(List.of(provider, fallbackProvider));

                ProviderCircuitBreaker circuitBreaker = new ProviderCircuitBreaker(
                                new ProviderCircuitBreakerProperties(3, Duration.ofSeconds(30), 2));

                // Simulate three consecutive retryable failures to open the primary circuit.
                for (int i = 0; i < 3; i++) {
                        assertThrows(
                                        RetryableProviderException.class,
                                        () -> circuitBreaker.execute(
                                                        "test-provider",
                                                        () -> {
                                                                throw new RetryableProviderException(
                                                                                "Primary unavailable",
                                                                                "test-provider",
                                                                                503,
                                                                                Duration.ZERO,
                                                                                null);
                                                        }));
                }

                ChatCompletionService failoverService = new ChatCompletionService(
                                multiProviderRegistry,
                                new ProviderRetryExecutor(
                                                new ProviderRetryProperties(1, Duration.ZERO, 2.0, Duration.ZERO),
                                                new ProviderRetrySleeper(),
                                                meterRegistry),
                                circuitBreaker,
                                meterRegistry);

                when(fallbackProvider.complete(any(ChatCompletionRequest.class)))
                                .thenReturn(new ChatCompletionResponse(
                                                "Fallback response", "fallback-test-model", Optional.empty()));

                ChatCompletionApiResponse response = failoverService.complete(createRequest(false));

                assertEquals("Fallback response", response.choices().getFirst().message().content());

                // The open circuit prevents another call to the primary provider.
                verify(provider, never()).complete(any(ChatCompletionRequest.class));
                verify(fallbackProvider).complete(any(ChatCompletionRequest.class));
        }

        private ChatCompletionApiRequest createRequest(boolean stream) {
                return new ChatCompletionApiRequest(
                                "test-model",
                                List.of(new ChatCompletionApiRequest.Message(
                                                ChatCompletionApiRequest.Role.user,
                                                "Hello")),
                                0.5,
                                100,
                                stream);
        }
}
