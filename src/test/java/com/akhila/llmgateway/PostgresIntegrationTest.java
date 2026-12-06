
package com.akhila.llmgateway;

import com.akhila.llmgateway.apikey.ApiKey;
import com.akhila.llmgateway.apikey.ApiKeyGenerator;
import com.akhila.llmgateway.apikey.ApiKeyRepository;
import com.akhila.llmgateway.apikey.GeneratedApiKey;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@Testcontainers
@SpringBootTest
class PostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Test
    void flywayShouldCreateUsersTable() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_name = 'users'",
                Integer.class);

        assertEquals(1, count);
    }

    @Test
    void flywayShouldCreateApiKeysTable() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_name = 'api_keys'",
                Integer.class);

        assertEquals(1, count);
    }

    @Test
    void contextLoads() {
        // Verifies that the Spring Boot application starts successfully.
    }

    @Test
    void shouldSaveAndRetrieveApiKey() {

        // 1. Create a user because api_keys.user_id has a foreign key
        UUID userId = UUID.randomUUID();

        jdbcTemplate.update(
                "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
                userId,
                "test-" + userId + "@example.com",
                "test-password-hash");

        // 2. Generate an API key
        ApiKeyGenerator generator = new ApiKeyGenerator();
        GeneratedApiKey generated = generator.generateApiKey();

        // 3. Create and save the entity
        ApiKey apiKey = new ApiKey(
                userId,
                "Integration Test Key",
                generated);

        ApiKey savedApiKey = apiKeyRepository.saveAndFlush(apiKey);

        // 4. Retrieve it using its prefix
        List<ApiKey> retrieved = apiKeyRepository
                .findAllByKeyPrefix(generated.keyPrefix());

        // 5. Verify the saved data
        assertEquals(1, retrieved.size());
        assertEquals(savedApiKey.getId(), retrieved.get(0).getId());
        assertEquals(userId, retrieved.get(0).getUserId());
        assertEquals(generated.keyPrefix(), retrieved.get(0).getKeyPrefix());
        assertEquals(generated.keyHash(), retrieved.get(0).getKeyHash());
    }

    @Test
    void shouldRevokeApiKey() {

        // 1. Create a user
        UUID userId = UUID.randomUUID();

        jdbcTemplate.update(
                "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
                userId,
                "revoke-" + userId + "@example.com",
                "test-password-hash");

        // 2. Generate an API key
        ApiKeyGenerator generator = new ApiKeyGenerator();
        GeneratedApiKey generated = generator.generateApiKey();

        // 3. Save the API key
        ApiKey apiKey = new ApiKey(
                userId,
                "Revocation Test Key",
                generated);

        ApiKey savedApiKey = apiKeyRepository.saveAndFlush(apiKey);

        // 4. Revoke the key
        savedApiKey.revoke();
        apiKeyRepository.saveAndFlush(savedApiKey);

        // 5. Retrieve it from PostgreSQL
        ApiKey revokedKey = apiKeyRepository
                .findById(savedApiKey.getId())
                .orElseThrow();

        // 6. Verify revocation timestamp exists
        assertNotNull(revokedKey.getRevokedAt());
    }
}
