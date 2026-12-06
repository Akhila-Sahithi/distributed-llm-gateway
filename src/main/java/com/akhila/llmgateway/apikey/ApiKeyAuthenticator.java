
package com.akhila.llmgateway.apikey;

import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component

public class ApiKeyAuthenticator {

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyGenerator apiKeyGenerator;

    public ApiKeyAuthenticator(
            ApiKeyRepository apiKeyRepository,
            ApiKeyGenerator apiKeyGenerator) {
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyGenerator = apiKeyGenerator;
    }

    public Optional<ApiKey> authenticate(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return Optional.empty();
        }

        String[] parts = rawKey.split("_", 3);

        if (parts.length != 3 || !parts[0].equals("llmgw")) {
            return Optional.empty();
        }

        String keyPrefix = parts[0] + "_" + parts[1];

        List<ApiKey> matchingKeys = apiKeyRepository.findAllByKeyPrefix(keyPrefix);

        String incomingHash = apiKeyGenerator.hashSecret(rawKey);

        for (ApiKey apiKey : matchingKeys) {
            if (apiKey.getRevokedAt() != null) {
                continue;
            }

            boolean matches = MessageDigest.isEqual(
                    incomingHash.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    apiKey.getKeyHash().getBytes(java.nio.charset.StandardCharsets.UTF_8));

            if (matches) {
                return Optional.of(apiKey);
            }
        }

        return Optional.empty();
    }
}
