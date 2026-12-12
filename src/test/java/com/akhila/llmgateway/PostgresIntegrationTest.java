
package com.akhila.llmgateway;

import com.akhila.llmgateway.apikey.ApiKey;
import com.akhila.llmgateway.apikey.ApiKeyGenerator;
import com.akhila.llmgateway.apikey.ApiKeyRepository;
import com.akhila.llmgateway.apikey.GeneratedApiKey;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.http.MediaType;

import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import io.micrometer.core.instrument.MeterRegistry;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class PostgresIntegrationTest {

        @Container
        static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

        @Container
        static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
                        .withExposedPorts(6379);

        @DynamicPropertySource
        static void configureProperties(DynamicPropertyRegistry registry) {
                registry.add("spring.datasource.url", postgres::getJdbcUrl);
                registry.add("spring.datasource.username", postgres::getUsername);
                registry.add("spring.datasource.password", postgres::getPassword);

                registry.add("spring.data.redis.host", redis::getHost);
                registry.add("spring.data.redis.port",
                                () -> redis.getMappedPort(6379));

                registry.add("app.bootstrap.token",
                                () -> "integration-bootstrap-token");
        }

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private ApiKeyRepository apiKeyRepository;

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private MeterRegistry meterRegistry;

        @Test
        void prometheusEndpointShouldRejectRequestWithoutApiKey() throws Exception {
                mockMvc.perform(get("/prometheus"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void prometheusEndpointShouldRejectInvalidApiKey() throws Exception {
                mockMvc.perform(get("/prometheus")
                                .header("Authorization", "Bearer invalid-api-key"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void prometheusEndpointShouldExposeMetricsForValidApiKey() throws Exception {
                GeneratedApiKey generated = createGeneratedApiKey();
                saveApiKey(generated);

                meterRegistry.counter(
                                "gateway.chat.requests",
                                "outcome", "success").increment();

                mockMvc.perform(get("/prometheus")
                                .header("Authorization", "Bearer " + generated.rawKey()))
                                .andExpect(status().isOk())
                                .andExpect(content().string(
                                                containsString("gateway_chat_requests_total")));
        }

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
                UUID userId = UUID.randomUUID();

                jdbcTemplate.update(
                                "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
                                userId,
                                "test-" + userId + "@example.com",
                                "test-password-hash");

                ApiKeyGenerator generator = new ApiKeyGenerator();
                GeneratedApiKey generated = generator.generateApiKey();

                ApiKey apiKey = new ApiKey(
                                userId,
                                "Integration Test Key",
                                generated);

                ApiKey savedApiKey = apiKeyRepository.saveAndFlush(apiKey);

                List<ApiKey> retrieved = apiKeyRepository
                                .findAllByKeyPrefix(generated.keyPrefix());

                assertEquals(1, retrieved.size());
                assertEquals(savedApiKey.getId(), retrieved.get(0).getId());
                assertEquals(userId, retrieved.get(0).getUserId());
                assertEquals(generated.keyPrefix(), retrieved.get(0).getKeyPrefix());
                assertEquals(generated.keyHash(), retrieved.get(0).getKeyHash());
        }

        @Test
        void shouldRevokeApiKey() {
                UUID userId = UUID.randomUUID();

                jdbcTemplate.update(
                                "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
                                userId,
                                "revoke-" + userId + "@example.com",
                                "test-password-hash");

                ApiKeyGenerator generator = new ApiKeyGenerator();
                GeneratedApiKey generated = generator.generateApiKey();

                ApiKey apiKey = new ApiKey(
                                userId,
                                "Revocation Test Key",
                                generated);

                ApiKey savedApiKey = apiKeyRepository.saveAndFlush(apiKey);

                savedApiKey.revoke();
                apiKeyRepository.saveAndFlush(savedApiKey);

                ApiKey revokedKey = apiKeyRepository
                                .findById(savedApiKey.getId())
                                .orElseThrow();

                assertNotNull(revokedKey.getRevokedAt());
        }

        @Test
        void healthEndpointShouldBePublic() throws Exception {
                mockMvc.perform(get("/health"))
                                .andExpect(status().isOk());
        }

        @Test
        void shouldIncludeRequestIdInUnauthorizedResponse() throws Exception {
                MvcResult result = mockMvc.perform(get("/api/test"))
                                .andExpect(status().isUnauthorized())
                                .andReturn();

                String requestId = result.getResponse().getHeader("X-Request-ID");

                assertNotNull(requestId);
                assertEquals(UUID.fromString(requestId).toString(), requestId);
        }

        @Test
        void shouldPreserveRequestIdInUnauthorizedResponse() throws Exception {
                String expectedRequestId = UUID.randomUUID().toString();

                MvcResult result = mockMvc.perform(get("/api/test")
                                .header("X-Request-ID", expectedRequestId))
                                .andExpect(status().isUnauthorized())
                                .andReturn();

                assertEquals(
                                expectedRequestId,
                                result.getResponse().getHeader("X-Request-ID"));
        }

        @Test
        void shouldRejectRequestWithoutApiKey() throws Exception {
                mockMvc.perform(get("/api/test"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void shouldRejectInvalidApiKey() throws Exception {
                mockMvc.perform(get("/api/test")
                                .header("Authorization", "Bearer invalid-api-key"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void shouldRejectRevokedApiKey() throws Exception {
                GeneratedApiKey generated = createGeneratedApiKey();
                ApiKey apiKey = saveApiKey(generated);

                apiKey.revoke();
                apiKeyRepository.saveAndFlush(apiKey);

                mockMvc.perform(get("/api/test")
                                .header("Authorization", "Bearer " + generated.rawKey()))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void shouldAllowRequestWithValidApiKey() throws Exception {
                GeneratedApiKey generated = createGeneratedApiKey();

                saveApiKey(generated);

                mockMvc.perform(get("/api/test")
                                .header("Authorization", "Bearer " + generated.rawKey()))
                                .andExpect(status().isNotFound());
        }

        @Test
        void shouldRejectBootstrapWithInvalidToken() throws Exception {
                mockMvc.perform(post("/bootstrap")
                                .header("X-Bootstrap-Token", "wrong-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"email":"first@example.com","keyName":"Initial key"}
                                                """))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void shouldReturn429WhenApiKeyExceedsRateLimit() throws Exception {
                GeneratedApiKey generated = createGeneratedApiKey();
                saveApiKey(generated);

                for (int i = 0; i < 10; i++) {
                        mockMvc.perform(post("/v1/chat/completions")
                                        .header("Authorization", "Bearer " + generated.rawKey())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{"))
                                        .andExpect(status().isBadRequest());
                }

                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + generated.rawKey())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(header().exists("Retry-After"))
                                .andExpect(jsonPath("$.error").value("rate_limit_exceeded"));
        }

        @Test
        void shouldMaintainIndependentRateLimitsForDifferentApiKeys()
                        throws Exception {
                GeneratedApiKey firstKey = createGeneratedApiKey();
                GeneratedApiKey secondKey = createGeneratedApiKey();

                saveApiKey(firstKey);
                saveApiKey(secondKey);

                for (int i = 0; i < 10; i++) {
                        mockMvc.perform(post("/v1/chat/completions")
                                        .header("Authorization", "Bearer " + firstKey.rawKey())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{"))
                                        .andExpect(status().isBadRequest());
                }

                // First API key has exhausted its limit.
                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + firstKey.rawKey())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                                .andExpect(status().isTooManyRequests());

                // Second API key has an independent counter.
                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + secondKey.rawKey())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                                .andExpect(status().isBadRequest());
        }

        @Test
        void shouldNotRateLimitHealthEndpoint() throws Exception {
                GeneratedApiKey generated = createGeneratedApiKey();
                saveApiKey(generated);

                for (int i = 0; i < 12; i++) {
                        mockMvc.perform(get("/health")
                                        .header("Authorization", "Bearer " + generated.rawKey()))
                                        .andExpect(status().isOk());
                }
        }

        @Test
        void shouldBootstrapFirstUserAndIssueUsableApiKey() throws Exception {
                jdbcTemplate.update("DELETE FROM api_keys");
                jdbcTemplate.update("DELETE FROM users");

                MvcResult result = mockMvc.perform(post("/bootstrap")
                                .header("X-Bootstrap-Token", "integration-bootstrap-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"email":"first@example.com","keyName":"Initial key"}
                                                """))
                                .andExpect(status().isCreated())
                                .andReturn();

                String responseBody = result.getResponse().getContentAsString();
                Matcher matcher = Pattern.compile("\"apiKey\":\"([^\"]+)\"")
                                .matcher(responseBody);

                org.junit.jupiter.api.Assertions.assertTrue(
                                matcher.find(), "Response should contain an API key");

                String issuedApiKey = matcher.group(1);

                assertEquals(1, jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM users", Integer.class));
                assertEquals(1, jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM api_keys", Integer.class));

                String storedHash = jdbcTemplate.queryForObject(
                                "SELECT key_hash FROM api_keys LIMIT 1", String.class);
                org.junit.jupiter.api.Assertions.assertNotEquals(issuedApiKey, storedHash);

                mockMvc.perform(get("/api/test")
                                .header("Authorization", "Bearer " + issuedApiKey))
                                .andExpect(status().isNotFound());

                mockMvc.perform(post("/bootstrap")
                                .header("X-Bootstrap-Token", "integration-bootstrap-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"email":"second@example.com","keyName":"Second key"}
                                                """))
                                .andExpect(status().isConflict());

                assertEquals(1, jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM users", Integer.class));
        }

        private GeneratedApiKey createGeneratedApiKey() {
                return new ApiKeyGenerator().generateApiKey();
        }

        private ApiKey saveApiKey(GeneratedApiKey generated) {
                UUID userId = UUID.randomUUID();

                jdbcTemplate.update(
                                "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
                                userId,
                                "security-test-" + userId + "@example.com",
                                "test-password-hash");

                ApiKey apiKey = new ApiKey(
                                userId,
                                "Security Integration Test Key",
                                generated);

                return apiKeyRepository.saveAndFlush(apiKey);
        }
}
