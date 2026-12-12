
package com.akhila.llmgateway.redis;

import com.akhila.llmgateway.LlmGatewayApplication;
import com.akhila.llmgateway.ratelimit.RedisRateLimiter;
import com.akhila.llmgateway.ratelimit.RateLimitResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Testcontainers
@SpringBootTest(classes = LlmGatewayApplication.class)
class RedisIntegrationTest {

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
        registry.add(
                "spring.data.redis.port",
                () -> redis.getMappedPort(6379));

        registry.add(
                "app.bootstrap.token",
                () -> "integration-bootstrap-token");

        registry.add("app.rate-limit.enabled", () -> true);
        registry.add("app.rate-limit.max-requests", () -> 3);
        registry.add("app.rate-limit.window", () -> "2s");
    }

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private RedisRateLimiter rateLimiter;

    @Test
    void shouldAllowRequestsWithinConfiguredLimit() {
        UUID apiKeyId = UUID.randomUUID();

        RateLimitResult first = rateLimiter.checkLimit(apiKeyId);
        RateLimitResult second = rateLimiter.checkLimit(apiKeyId);
        RateLimitResult third = rateLimiter.checkLimit(apiKeyId);

        assertTrue(first.allowed());
        assertTrue(second.allowed());
        assertTrue(third.allowed());

        assertEquals(1, first.currentCount());
        assertEquals(2, second.currentCount());
        assertEquals(3, third.currentCount());
    }

    @Test
    void shouldRejectRequestsWhenLimitIsExceeded() {
        UUID apiKeyId = UUID.randomUUID();

        rateLimiter.checkLimit(apiKeyId);
        rateLimiter.checkLimit(apiKeyId);
        rateLimiter.checkLimit(apiKeyId);

        RateLimitResult fourth = rateLimiter.checkLimit(apiKeyId);

        assertFalse(fourth.allowed());
        assertEquals(4, fourth.currentCount());
    }

    @Test
    void shouldMaintainIndependentLimitsForDifferentApiKeys() {
        UUID firstApiKey = UUID.randomUUID();
        UUID secondApiKey = UUID.randomUUID();

        rateLimiter.checkLimit(firstApiKey);
        rateLimiter.checkLimit(firstApiKey);
        rateLimiter.checkLimit(firstApiKey);

        RateLimitResult firstKeyResult = rateLimiter.checkLimit(firstApiKey);

        RateLimitResult secondKeyResult = rateLimiter.checkLimit(secondApiKey);

        assertFalse(firstKeyResult.allowed());
        assertTrue(secondKeyResult.allowed());
        assertEquals(1, secondKeyResult.currentCount());
    }

    @Test
    void shouldResetCounterAfterWindowExpires() throws InterruptedException {
        UUID apiKeyId = UUID.randomUUID();

        rateLimiter.checkLimit(apiKeyId);
        rateLimiter.checkLimit(apiKeyId);
        rateLimiter.checkLimit(apiKeyId);

        RateLimitResult blocked = rateLimiter.checkLimit(apiKeyId);
        assertFalse(blocked.allowed());

        // Wait for the two-second Redis window to expire.
        Thread.sleep(2200);

        RateLimitResult afterExpiry = rateLimiter.checkLimit(apiKeyId);

        assertTrue(afterExpiry.allowed());
        assertEquals(1, afterExpiry.currentCount());
    }

    @Test
    void shouldStoreAndRetrieveValueFromRedis() {
        String key = "integration-test:" + UUID.randomUUID();
        String expectedValue = "redis-is-working";

        redisTemplate.opsForValue().set(key, expectedValue);

        String actualValue = redisTemplate.opsForValue().get(key);

        assertNotNull(actualValue);
        assertEquals(expectedValue, actualValue);
    }

    @Test
    void shouldEnforceLimitWhenRequestsArriveConcurrently() throws Exception {
        UUID apiKeyId = UUID.randomUUID();

        int numberOfRequests = 20;

        ExecutorService executor = Executors.newFixedThreadPool(numberOfRequests);

        CountDownLatch ready = new CountDownLatch(numberOfRequests);
        CountDownLatch start = new CountDownLatch(1);

        AtomicInteger allowedRequests = new AtomicInteger();

        try {
            var futures = new java.util.ArrayList<Future<?>>();

            for (int i = 0; i < numberOfRequests; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();

                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "Timed out waiting to start requests");
                    }

                    RateLimitResult result = rateLimiter.checkLimit(apiKeyId);

                    if (result.allowed()) {
                        allowedRequests.incrementAndGet();
                    }

                    return null;
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));

            start.countDown();

            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }

            assertEquals(3, allowedRequests.get());

        } finally {
            executor.shutdownNow();
        }
    }

}
