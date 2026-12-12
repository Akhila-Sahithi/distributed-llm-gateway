
package com.akhila.llmgateway.ratelimit;

import com.akhila.llmgateway.ratelimit.config.RateLimitProperties;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisRateLimiter {

    private static final String RATE_LIMIT_KEY_PREFIX = "rate-limit:apikey:";

    private static final DefaultRedisScript<List> RATE_LIMIT_SCRIPT;

    static {
        RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();

        RATE_LIMIT_SCRIPT.setScriptText("""
                local current = redis.call('INCR', KEYS[1])

                if current == 1 then
                    redis.call('PEXPIRE', KEYS[1], ARGV[1])
                end

                local ttl = redis.call('PTTL', KEYS[1])

                return {current, ttl}
                """);

        RATE_LIMIT_SCRIPT.setResultType(List.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final RateLimitProperties properties;

    public RedisRateLimiter(
            StringRedisTemplate redisTemplate,
            RateLimitProperties properties) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate);
        this.properties = Objects.requireNonNull(properties);
    }

    public RateLimitResult checkLimit(UUID apiKeyId) {
        Objects.requireNonNull(apiKeyId, "apiKeyId must not be null");

        String redisKey = RATE_LIMIT_KEY_PREFIX + apiKeyId;

        List<?> result = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                List.of(redisKey),
                String.valueOf(properties.window().toMillis()));

        if (result == null || result.size() != 2) {
            throw new IllegalStateException(
                    "Redis returned an invalid rate-limit result");
        }

        long currentCount = ((Number) result.get(0)).longValue();
        long remainingMillis = ((Number) result.get(1)).longValue();

        long remainingSeconds = remainingMillis <= 0
                ? 0
                : (remainingMillis / 1000)
                        + (remainingMillis % 1000 == 0 ? 0 : 1);

        boolean allowed = currentCount <= properties.maxRequests();

        return new RateLimitResult(
                allowed,
                currentCount,
                remainingSeconds);
    }
}
