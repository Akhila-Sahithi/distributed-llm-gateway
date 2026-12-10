package com.akhila.llmgateway.provider;

import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class ProviderRegistry {

    private final List<LlmProvider> providers;

    public ProviderRegistry(List<LlmProvider> providers) {
        this.providers = List.copyOf(
                Objects.requireNonNull(providers, "providers must not be null"));
    }

    public LlmProvider getProvider(String logicalModel) {
        Objects.requireNonNull(logicalModel, "logicalModel must not be null");

        List<LlmProvider> matchingProviders = providers.stream()
                .filter(provider -> supportsModel(provider, logicalModel))
                .toList();

        if (matchingProviders.isEmpty()) {
            throw new IllegalArgumentException(
                    "No provider supports model: " + logicalModel);
        }

        if (matchingProviders.size() > 1) {
            throw new IllegalStateException(
                    "Multiple providers support model: " + logicalModel);
        }

        return matchingProviders.getFirst();
    }

    private boolean supportsModel(LlmProvider provider, String logicalModel) {
        try {
            return provider.resolveModel(logicalModel) != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}