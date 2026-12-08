
package com.akhila.llmgateway.provider;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.*;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.akhila.llmgateway.provider.config.OpenAiCompatibleProviderProperties;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class OpenAiCompatibleProviderTest {

    private static final String ENDPOINT = "/v1/chat/completions";

    private WireMockServer wireMockServer;
    private OpenAiCompatibleProvider provider;

    @BeforeEach
    void setUp() {
        wireMockServer = new WireMockServer(options().dynamicPort());
        wireMockServer.start();

        OpenAiCompatibleProviderProperties properties = new OpenAiCompatibleProviderProperties(
                wireMockServer.baseUrl() + "/v1",
                "test-api-key",
                Duration.ofSeconds(5),
                Map.of("gpt-4o-mini", "test-provider-model"));

        provider = new OpenAiCompatibleProvider(properties, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        wireMockServer.stop();
    }

    private ChatCompletionRequest createRequest() {
        return new ChatCompletionRequest(
                "gpt-4o-mini",
                List.of(new ChatMessage(ChatMessage.Role.USER, "Hello")),
                0.7,
                100);
    }

    @Test
    void completeShouldSendRequestAndParseResponse() {
        wireMockServer.stubFor(post(urlEqualTo(ENDPOINT))
                .withHeader("Authorization", equalTo("Bearer test-api-key"))
                .withHeader("Content-Type", containing("application/json"))
                .withRequestBody(containing("\"model\":\"test-provider-model\""))
                .willReturn(okJson("""
                        {
                          "model": "test-provider-model",
                          "choices": [
                            {
                              "message": {
                                "role": "assistant",
                                "content": "Hello from the provider"
                              }
                            }
                          ],
                          "usage": {
                            "prompt_tokens": 5,
                            "completion_tokens": 4,
                            "total_tokens": 9
                          }
                        }
                        """)));

        ChatCompletionResponse response = provider.complete(createRequest());

        assertEquals("Hello from the provider", response.content());
        assertEquals("test-provider-model", response.model());
        assertEquals(Optional.of(new TokenUsage(5, 4, 9)), response.usage());

        wireMockServer.verify(1, postRequestedFor(urlEqualTo(ENDPOINT)));
    }

    @Test
    void streamShouldDeliverChunksAndComplete() {
        wireMockServer.stubFor(post(urlEqualTo(ENDPOINT))
                .withRequestBody(containing("\"stream\":true"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/event-stream")
                        .withBody("""
                                data: {"choices":[{"delta":{"content":"Hello "}}]}

                                data: {"choices":[{"delta":{"content":"world"}}]}

                                data: {"choices":[],"usage":{"prompt_tokens":5,"completion_tokens":2,"total_tokens":7}}

                                data: [DONE]

                                """)));

        List<String> chunks = new ArrayList<>();
        AtomicReference<Optional<TokenUsage>> usage = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        AtomicReference<Boolean> completed = new AtomicReference<>(false);

        provider.stream(createRequest(), new StreamHandler() {
            @Override
            public void onChunk(String chunk) {
                chunks.add(chunk);
            }

            @Override
            public void onComplete(Optional<TokenUsage> finalUsage) {
                usage.set(finalUsage);
                completed.set(true);
            }

            @Override
            public void onError(
                    com.akhila.llmgateway.provider.exception.ProviderException exception) {
                error.set(exception);
            }
        });

        assertEquals(List.of("Hello ", "world"), chunks);
        assertEquals(Optional.of(new TokenUsage(5, 2, 7)), usage.get());
        assertTrue(completed.get());
        assertNull(error.get());
    }

    @Test
    void completeShouldClassifyBadRequestAsNonRetryable() {
        wireMockServer.stubFor(post(urlEqualTo(ENDPOINT))
                .willReturn(aResponse().withStatus(400).withBody("""
                        {"error":{"message":"Invalid request"}}
                        """)));

        assertThrows(
                NonRetryableProviderException.class,
                () -> provider.complete(createRequest()));
    }

    @Test
    void completeShouldClassifyRateLimitAsRetryable() {
        wireMockServer.stubFor(post(urlEqualTo(ENDPOINT))
                .willReturn(aResponse()
                        .withStatus(429)
                        .withHeader("Retry-After", "2")
                        .withBody("""
                                {"error":{"message":"Rate limit exceeded"}}
                                """)));

        assertThrows(
                RetryableProviderException.class,
                () -> provider.complete(createRequest()));
    }

    @Test
    void completeShouldClassifyServerErrorAsRetryable() {
        wireMockServer.stubFor(post(urlEqualTo(ENDPOINT))
                .willReturn(aResponse()
                        .withStatus(500)
                        .withBody("""
                                {"error":{"message":"Internal server error"}}
                                """)));

        assertThrows(
                RetryableProviderException.class,
                () -> provider.complete(createRequest()));
    }

    @Test
    void completeShouldRejectMalformedJsonResponse() {
        wireMockServer.stubFor(post(urlEqualTo(ENDPOINT))
                .willReturn(ok()
                        .withHeader("Content-Type", "application/json")
                        .withBody("{invalid-json")));

        assertThrows(
                NonRetryableProviderException.class,
                () -> provider.complete(createRequest()));
    }
}
