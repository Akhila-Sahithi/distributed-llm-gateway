
package com.akhila.llmgateway.provider;

import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Order(2)
@Component
public class MockProvider implements LlmProvider {

    private static final String PROVIDER_NAME = "mock";
    private static final int CHUNK_SIZE = 8;

    private static final Map<String, String> SUPPORTED_MODELS = Map.of(
            "mock-model", "mock-model-v1");

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public ChatCompletionResponse complete(ChatCompletionRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        String providerModel = resolveModel(request.model());

        String prompt = request.messages()
                .get(request.messages().size() - 1)
                .content();

        String response = "Mock response to: " + prompt;

        return new ChatCompletionResponse(
                response,
                providerModel,
                Optional.empty());
    }

    @Override
    public void stream(ChatCompletionRequest request, StreamHandler handler) {
        Objects.requireNonNull(handler, "handler must not be null");

        ChatCompletionResponse response;

        try {
            response = complete(request);
        } catch (IllegalArgumentException exception) {
            handler.onError(new NonRetryableProviderException(
                    exception.getMessage(),
                    PROVIDER_NAME,
                    null,
                    exception));
            return;
        }

        String content = response.content();

        for (int i = 0; i < content.length(); i += CHUNK_SIZE) {
            int end = Math.min(i + CHUNK_SIZE, content.length());
            handler.onChunk(content.substring(i, end));
        }

        handler.onComplete(response.usage());
    }

    @Override
    public String resolveModel(String logicalModel) {
        Objects.requireNonNull(logicalModel, "logicalModel must not be null");

        String providerModel = SUPPORTED_MODELS.get(logicalModel);

        if (providerModel == null) {
            throw new IllegalArgumentException(
                    "Unsupported model for mock provider: " + logicalModel);
        }

        return providerModel;
    }
}
