
package com.akhila.llmgateway.service;

import com.akhila.llmgateway.api.dto.request.ChatCompletionApiRequest;
import com.akhila.llmgateway.api.dto.response.ChatCompletionApiResponse;
import com.akhila.llmgateway.provider.ChatCompletionRequest;
import com.akhila.llmgateway.provider.ChatCompletionResponse;
import com.akhila.llmgateway.provider.ChatMessage;
import com.akhila.llmgateway.provider.LlmProvider;
import com.akhila.llmgateway.provider.ProviderCircuitBreaker;
import com.akhila.llmgateway.provider.ProviderRegistry;
import com.akhila.llmgateway.provider.ProviderRetryExecutor;
import com.akhila.llmgateway.provider.TokenUsage;
import com.akhila.llmgateway.provider.exception.ProviderCircuitBreakerOpenException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ChatCompletionService {

        private final ProviderRegistry providerRegistry;
        private final ProviderRetryExecutor retryExecutor;
        private final MeterRegistry meterRegistry;
        private final ProviderCircuitBreaker circuitBreaker;

        public ChatCompletionService(
                        ProviderRegistry providerRegistry,
                        ProviderRetryExecutor retryExecutor,
                        ProviderCircuitBreaker circuitBreaker,
                        MeterRegistry meterRegistry) {

                this.providerRegistry = Objects.requireNonNull(providerRegistry);
                this.retryExecutor = Objects.requireNonNull(retryExecutor);
                this.circuitBreaker = Objects.requireNonNull(circuitBreaker);
                this.meterRegistry = Objects.requireNonNull(meterRegistry);
        }

        public ChatCompletionApiResponse complete(ChatCompletionApiRequest request) {
                Timer.Sample sample = Timer.start(meterRegistry);

                try {
                        ChatCompletionApiResponse response = doComplete(request);

                        meterRegistry.counter(
                                        "gateway.chat.requests",
                                        "outcome", "success")
                                        .increment();

                        return response;

                } catch (RuntimeException exception) {
                        meterRegistry.counter(
                                        "gateway.chat.requests",
                                        "outcome", "failure")
                                        .increment();

                        throw exception;

                } finally {
                        sample.stop(
                                        Timer.builder("gateway.chat.duration")
                                                        .register(meterRegistry));
                }
        }

        private ChatCompletionApiResponse doComplete(ChatCompletionApiRequest request) {
                Objects.requireNonNull(request, "request must not be null");

                if (Boolean.TRUE.equals(request.stream())) {
                        throw new IllegalArgumentException("Streaming is not supported yet");
                }

                List<ChatMessage> messages = request.messages().stream()
                                .map(message -> new ChatMessage(
                                                ChatMessage.Role.valueOf(message.role().name().toUpperCase()),
                                                message.content()))
                                .toList();

                ChatCompletionRequest providerRequest = new ChatCompletionRequest(
                                request.model(),
                                messages,
                                request.temperature(),
                                request.maxTokens());

                List<LlmProvider> providers = providerRegistry.getProviders(request.model());

                RuntimeException lastFailure = null;

                for (LlmProvider provider : providers) {
                        try {
                                ChatCompletionResponse providerResponse = Objects.requireNonNull(
                                                circuitBreaker.execute(
                                                                provider.getProviderName(),
                                                                () -> retryExecutor.complete(provider,
                                                                                providerRequest)),
                                                "Provider returned a null response");

                                return mapResponse(request, providerResponse);

                        } catch (RetryableProviderException | ProviderCircuitBreakerOpenException exception) {
                                lastFailure = exception;
                        }
                }

                throw Objects.requireNonNull(lastFailure, "No provider produced a response");
        }

        private ChatCompletionApiResponse mapResponse(
                        ChatCompletionApiRequest request,
                        ChatCompletionResponse providerResponse) {

                return new ChatCompletionApiResponse(
                                "chatcmpl-" + UUID.randomUUID(),
                                "chat.completion",
                                Instant.now().getEpochSecond(),
                                request.model(),
                                List.of(new ChatCompletionApiResponse.Choice(
                                                0,
                                                new ChatCompletionApiResponse.Message(
                                                                "assistant",
                                                                providerResponse.content()),
                                                "stop")),
                                mapUsage(providerResponse.usage().orElse(null)));
        }

        private ChatCompletionApiResponse.Usage mapUsage(TokenUsage usage) {
                if (usage == null) {
                        return null;
                }

                return new ChatCompletionApiResponse.Usage(
                                usage.promptTokens(),
                                usage.completionTokens(),
                                usage.totalTokens());
        }
}
