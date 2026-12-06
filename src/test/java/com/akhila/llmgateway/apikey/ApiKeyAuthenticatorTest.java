
package com.akhila.llmgateway.apikey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApiKeyAuthenticatorTest {

    private ApiKeyRepository repository;
    private ApiKeyGenerator generator;
    private ApiKeyAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        repository = mock(ApiKeyRepository.class);
        generator = new ApiKeyGenerator();
        authenticator = new ApiKeyAuthenticator(repository, generator);
    }

    @Test
    void shouldAuthenticateValidApiKey() {
        GeneratedApiKey generated = generator.generateApiKey();

        ApiKey apiKey = new ApiKey(
                UUID.randomUUID(),
                "Test Key",
                generated);

        when(repository.findAllByKeyPrefix(generated.keyPrefix()))
                .thenReturn(List.of(apiKey));

        Optional<ApiKey> result = authenticator.authenticate(generated.rawKey());

        assertTrue(result.isPresent());
        assertEquals(apiKey.getId(), result.get().getId());
    }

    @Test
    void shouldRejectInvalidApiKey() {
        GeneratedApiKey generated = generator.generateApiKey();

        when(repository.findAllByKeyPrefix(generated.keyPrefix()))
                .thenReturn(List.of());

        Optional<ApiKey> result = authenticator.authenticate(generated.rawKey());

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldRejectRevokedApiKey() {
        GeneratedApiKey generated = generator.generateApiKey();

        ApiKey apiKey = new ApiKey(
                UUID.randomUUID(),
                "Revoked Key",
                generated);

        apiKey.revoke();

        when(repository.findAllByKeyPrefix(generated.keyPrefix()))
                .thenReturn(List.of(apiKey));

        Optional<ApiKey> result = authenticator.authenticate(generated.rawKey());

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldRejectNullOrBlankApiKey() {
        assertTrue(authenticator.authenticate(null).isEmpty());
        assertTrue(authenticator.authenticate("").isEmpty());
        assertTrue(authenticator.authenticate("   ").isEmpty());

        verifyNoInteractions(repository);
    }

    @Test
    void shouldRejectMalformedApiKey() {
        assertTrue(authenticator.authenticate("invalid-key").isEmpty());
        assertTrue(authenticator.authenticate("wrong_prefix_secret").isEmpty());

        verifyNoInteractions(repository);
    }
}
