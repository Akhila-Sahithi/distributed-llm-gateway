package com.akhila.llmgateway.provider;

public interface LlmProvider {

    String getProviderName();

    /**
     * Generates a complete response.
     *
     * @throws com.akhila.llmgateway.provider.exception.ProviderException
     *                                                                    when the
     *                                                                    provider
     *                                                                    request
     *                                                                    fails
     */
    ChatCompletionResponse complete(ChatCompletionRequest request);

    /**
     * Streams a response through the supplied handler.
     * Once the first chunk is emitted, the operation must not fail over
     * to another provider.
     *
     * Implementations must send exactly one terminal event.
     */
    void stream(ChatCompletionRequest request, StreamHandler handler);

    /**
     * Maps a gateway logical model name to this provider's model identifier.
     *
     * @param logicalModel gateway model name
     * @return provider-specific model identifier
     * @throws IllegalArgumentException if the model is unsupported
     */
    String resolveModel(String logicalModel);
}
