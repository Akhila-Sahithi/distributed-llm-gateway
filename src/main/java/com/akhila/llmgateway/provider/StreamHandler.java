package com.akhila.llmgateway.provider;

import com.akhila.llmgateway.provider.exception.ProviderException;
import java.util.Optional;

/**
 * Receives events from an LLM streaming operation.
 *
 * Implementations must:
 * - Send zero or more chunks.
 * - Send exactly one terminal event: onComplete or onError.
 * - Never send chunks after a terminal event.
 * - Report provider failures through onError.
 */
public interface StreamHandler {

    void onChunk(String content);

    void onComplete(Optional<TokenUsage> usage);

    void onError(ProviderException error);
}
