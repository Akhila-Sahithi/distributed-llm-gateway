
package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.*;

import com.akhila.llmgateway.provider.exception.ProviderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MockProviderTest {

    private MockProvider provider;

    @BeforeEach
    void setUp() {
        provider = new MockProvider();
    }

    @Test
    void shouldReturnProviderName() {
        assertEquals("mock", provider.getProviderName());
    }

    @Test
    void shouldResolveSupportedModel() {
        assertEquals("mock-model-v1", provider.resolveModel("mock-model"));
    }

    @Test
    void shouldRejectUnsupportedModel() {
        assertThrows(
                IllegalArgumentException.class,
                () -> provider.resolveModel("unknown-model"));
    }

    @Test
    void shouldGenerateCompletionResponse() {
        ChatCompletionRequest request = createRequest("Hello");

        ChatCompletionResponse response = provider.complete(request);

        assertEquals("Mock response to: Hello", response.content());
        assertEquals("mock-model-v1", response.model());
        assertEquals(Optional.empty(), response.usage());
    }

    @Test
    void shouldRejectNullRequest() {
        assertThrows(
                NullPointerException.class,
                () -> provider.complete(null));
    }

    @Test
    void shouldStreamResponseInChunksAndCompleteOnce() {
        ChatCompletionRequest request = createRequest("Hello");
        RecordingStreamHandler handler = new RecordingStreamHandler();

        provider.stream(request, handler);

        assertEquals("Mock response to: Hello", String.join("", handler.chunks));
        assertEquals(1, handler.completeCount);
        assertEquals(0, handler.errorCount);
        assertEquals(Optional.empty(), handler.usage);
    }

    @Test
    void shouldReportUnsupportedModelThroughStreamError() {
        ChatCompletionRequest request = new ChatCompletionRequest(
                "unknown-model",
                List.of(new ChatMessage(ChatMessage.Role.USER, "Hello")),
                null,
                null);

        RecordingStreamHandler handler = new RecordingStreamHandler();

        provider.stream(request, handler);

        assertEquals(0, handler.completeCount);
        assertEquals(1, handler.errorCount);
        assertNotNull(handler.error);
    }

    @Test
    void shouldRejectNullStreamHandler() {
        assertThrows(
                NullPointerException.class,
                () -> provider.stream(createRequest("Hello"), null));
    }

    private ChatCompletionRequest createRequest(String prompt) {
        return new ChatCompletionRequest(
                "mock-model",
                List.of(new ChatMessage(ChatMessage.Role.USER, prompt)),
                null,
                null);
    }

    private static class RecordingStreamHandler implements StreamHandler {

        private final List<String> chunks = new ArrayList<>();
        private int completeCount;
        private int errorCount;
        private Optional<TokenUsage> usage;
        private ProviderException error;

        @Override
        public void onChunk(String content) {
            chunks.add(content);
        }

        @Override
        public void onComplete(Optional<TokenUsage> usage) {
            completeCount++;
            this.usage = usage;
        }

        @Override
        public void onError(ProviderException error) {
            errorCount++;
            this.error = error;
        }
    }
}
