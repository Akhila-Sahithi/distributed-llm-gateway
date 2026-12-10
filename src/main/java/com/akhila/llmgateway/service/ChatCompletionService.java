package com.akhila.llmgateway.service;

import com.akhila.llmgateway.api.dto.request.ChatCompletionApiRequest;
import com.akhila.llmgateway.api.dto.response.ChatCompletionApiResponse;
import com.akhila.llmgateway.provider.ChatCompletionRequest;
import com.akhila.llmgateway.provider.ChatCompletionResponse;
import com.akhila.llmgateway.provider.ChatMessage;
import com.akhila.llmgateway.provider.LlmProvider;
import com.akhila.llmgateway.provider.ProviderRegistry;
import com.akhila.llmgateway.provider.TokenUsage;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ChatCompletionService {

    private final ProviderRegistry providerRegistry;

    public ChatCompletionService(ProviderRegistry providerRegistry) {
        this.providerRegistry = Objects.requireNonNull(providerRegistry);
    }

    public ChatCompletionApiResponse complete(ChatCompletionApiRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        if (Boolean.TRUE.equals(request.stream())) {
            throw new IllegalArgumentException(
                    "Streaming is not supported yet");
        }

        LlmProvider provider = providerRegistry.getProvider(request.model());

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

        ChatCompletionResponse providerResponse = Objects.requireNonNull(
                provider.complete(providerRequest),
                "Provider returned a null response");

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