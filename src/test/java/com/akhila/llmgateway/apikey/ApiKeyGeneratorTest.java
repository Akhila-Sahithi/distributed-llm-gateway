package com.akhila.llmgateway.apikey;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ApiKeyGeneratorTest {

    @Test
    void generateSecret_shouldReturn43Characters() {
        ApiKeyGenerator apiKeyGenerator = new ApiKeyGenerator();

        String secret = apiKeyGenerator.generateSecret();

        assertNotNull(secret);
        assertEquals(43, secret.length());
    }

    @Test
    void generateSecret_shouldGenerateUniqueSecrets() {
        ApiKeyGenerator apiKeyGenerator = new ApiKeyGenerator();

        String secret1 = apiKeyGenerator.generateSecret();
        String secret2 = apiKeyGenerator.generateSecret();

        assertNotEquals(secret1, secret2);
    }

    @Test
    void hashSecret_shouldReturn64HexCharacters() {
        ApiKeyGenerator apiKeyGenerator = new ApiKeyGenerator();

        String hash = apiKeyGenerator.hashSecret("my-test-api-key");

        assertNotNull(hash);
        assertEquals(64, hash.length());
    }

    @Test
    void hashSecret_shouldReturnSameHashForSameInput() {
        ApiKeyGenerator apiKeyGenerator = new ApiKeyGenerator();

        String hash1 = apiKeyGenerator.hashSecret("my-test-api-key");
        String hash2 = apiKeyGenerator.hashSecret("my-test-api-key");

        assertEquals(hash1, hash2);
    }

    @Test
    void generateApiKey_shouldGenerateCorrectKeyFormat() {
        ApiKeyGenerator generator = new ApiKeyGenerator();

        GeneratedApiKey generated = generator.generateApiKey();

        assertTrue(generated.rawKey().startsWith("llmgw_"));
        assertEquals(18, generated.keyPrefix().length());

        // Verify the raw key starts with the complete prefix
        assertTrue(generated.rawKey().startsWith(
                generated.keyPrefix() + "_"));

        // Extract the secret using the known prefix length
        String secret = generated.rawKey().substring(
                generated.keyPrefix().length() + 1);

        assertEquals(43, secret.length());
    }

    @Test
    void generateApiKey_shouldStoreHashOfCompleteKey() {
        ApiKeyGenerator generator = new ApiKeyGenerator();

        GeneratedApiKey generated = generator.generateApiKey();

        assertEquals(
                generator.hashSecret(generated.rawKey()),
                generated.keyHash());
    }

    @Test
    void generateApiKey_shouldGenerateUniqueKeys() {
        ApiKeyGenerator generator = new ApiKeyGenerator();

        GeneratedApiKey first = generator.generateApiKey();
        GeneratedApiKey second = generator.generateApiKey();

        assertNotEquals(first.rawKey(), second.rawKey());
        assertNotEquals(first.keyHash(), second.keyHash());
    }
}