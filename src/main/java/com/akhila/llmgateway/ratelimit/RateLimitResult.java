
package com.akhila.llmgateway.ratelimit;

public record RateLimitResult(
        boolean allowed,
        long currentCount,
        long remainingSeconds) {
}
