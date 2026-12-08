package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TokenUsageTest {

    @Test
    void shouldCreateValidTokenUsage() {
        var usage = new TokenUsage(10, 20, 30);

        assertEquals(10, usage.promptTokens());
        assertEquals(20, usage.completionTokens());
        assertEquals(30, usage.totalTokens());
    }

    @Test
    void shouldRejectNegativeTokenCounts() {
        assertThrows(IllegalArgumentException.class, () -> new TokenUsage(-1, 20, 19));
        assertThrows(IllegalArgumentException.class, () -> new TokenUsage(10, -1, 9));
        assertThrows(IllegalArgumentException.class, () -> new TokenUsage(10, 20, -1));
    }

    @Test
    void shouldRejectInconsistentTotal() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new TokenUsage(10, 20, 35));
    }
}
