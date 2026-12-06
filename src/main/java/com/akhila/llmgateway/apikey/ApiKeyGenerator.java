package com.akhila.llmgateway.apikey;

import java.security.SecureRandom;
import java.util.Base64;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

@Component
public class ApiKeyGenerator {
    private static final int SECRET_BYTES = 32;
    private final SecureRandom secureRandom = new SecureRandom();

    public String generateSecret() {
        byte[] secretBytes = new byte[SECRET_BYTES];
        secureRandom.nextBytes(secretBytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(secretBytes);
    }

    public String hashSecret(String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hashBytes = digest.digest(
                    secret.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hashBytes);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public GeneratedApiKey generateApiKey() {

        // 1. Generate 32 cryptographically secure random bytes
        byte[] randomBytes = new byte[SECRET_BYTES];
        secureRandom.nextBytes(randomBytes);

        // 2. Convert all 32 bytes into a URL-safe secret
        String secret = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        // 3. Derive a 12-character hexadecimal prefix
        String keyPrefix = "llmgw_" +
                HexFormat.of().formatHex(randomBytes, 0, 6);

        // 4. Combine prefix and secret into the complete API key
        String rawKey = keyPrefix + "_" + secret;

        // 5. Hash the complete API key
        String keyHash = hashSecret(rawKey);

        // 6. Return all three values
        return new GeneratedApiKey(rawKey, keyPrefix, keyHash);
    }
}
