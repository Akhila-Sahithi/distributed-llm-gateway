
package com.akhila.llmgateway.api;

import com.akhila.llmgateway.apikey.ApiKey;
import com.akhila.llmgateway.apikey.ApiKeyAuthenticator;
import com.akhila.llmgateway.apikey.ApiKeyGenerator;
import com.akhila.llmgateway.apikey.GeneratedApiKey;
import com.akhila.llmgateway.security.SecurityConfig;
import com.akhila.llmgateway.service.ChatCompletionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.akhila.llmgateway.api.dto.response.ChatCompletionApiResponse;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.ratelimit.RedisRateLimiter;
import com.akhila.llmgateway.ratelimit.config.RateLimitProperties;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatCompletionController.class)
@Import(SecurityConfig.class)
class ChatCompletionControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private ChatCompletionService chatCompletionService;

        @MockitoBean
        private ApiKeyAuthenticator apiKeyAuthenticator;

        @MockitoBean
        RedisRateLimiter rateLimiter;

        @MockitoBean
        RateLimitProperties rateLimitProperties;

        private String rawApiKey;

        @BeforeEach
        void setUp() {
                // Disable rate limiting for controller tests.
                when(rateLimitProperties.enabled()).thenReturn(false);

                // Generate an API key for authenticated requests.
                ApiKeyGenerator generator = new ApiKeyGenerator();
                GeneratedApiKey generated = generator.generateApiKey();
                rawApiKey = generated.rawKey();

                ApiKey apiKey = new ApiKey(
                                UUID.randomUUID(),
                                "Controller Test Key",
                                generated);

                when(apiKeyAuthenticator.authenticate(rawApiKey))
                                .thenReturn(Optional.of(apiKey));
        }

        @Test
        void shouldRejectRequestWithoutApiKey() throws Exception {
                mockMvc.perform(post("/v1/chat/completions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "mock-model",
                                                  "messages": [
                                                    {"role": "user", "content": "Hello"}
                                                  ]
                                                }
                                                """))
                                .andExpect(status().isUnauthorized());

                verifyNoInteractions(chatCompletionService);
        }

        @Test
        void shouldReturnChatCompletionForAuthenticatedRequest() throws Exception {
                ChatCompletionApiResponse response = new ChatCompletionApiResponse(
                                "chatcmpl-test-123",
                                "chat.completion",
                                1730000000L,
                                "mock-model",
                                java.util.List.of(
                                                new ChatCompletionApiResponse.Choice(
                                                                0,
                                                                new ChatCompletionApiResponse.Message(
                                                                                "assistant",
                                                                                "Hello! How can I help you?"),
                                                                "stop")),
                                new ChatCompletionApiResponse.Usage(10, 8, 18));

                when(chatCompletionService.complete(any()))
                                .thenReturn(response);

                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + rawApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "mock-model",
                                                  "messages": [
                                                    {"role": "user", "content": "Hello"}
                                                  ]
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value("chatcmpl-test-123"))
                                .andExpect(jsonPath("$.object").value("chat.completion"))
                                .andExpect(jsonPath("$.model").value("mock-model"))
                                .andExpect(jsonPath("$.choices[0].message.role").value("assistant"))
                                .andExpect(jsonPath("$.choices[0].message.content")
                                                .value("Hello! How can I help you?"))
                                .andExpect(jsonPath("$.choices[0].finish_reason").value("stop"))
                                .andExpect(jsonPath("$.usage.prompt_tokens").value(10))
                                .andExpect(jsonPath("$.usage.completion_tokens").value(8))
                                .andExpect(jsonPath("$.usage.total_tokens").value(18));

                verify(chatCompletionService).complete(any());
        }

        @Test
        void shouldRejectRequestWithBlankModel() throws Exception {
                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + rawApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "",
                                                  "messages": [
                                                    {"role": "user", "content": "Hello"}
                                                  ]
                                                }
                                                """))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.error").value("invalid_request"));

                verifyNoInteractions(chatCompletionService);
        }

        @Test
        void shouldRejectRequestWithEmptyMessages() throws Exception {
                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + rawApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "mock-model",
                                                  "messages": []
                                                }
                                                """))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.error").value("invalid_request"));

                verifyNoInteractions(chatCompletionService);
        }

        @Test
        void shouldRejectMalformedJson() throws Exception {
                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + rawApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "mock-model",
                                                  "messages": [
                                                    {"role": "user", "content":
                                                """))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.error").value("invalid_request"));

                verifyNoInteractions(chatCompletionService);
        }

        @Test
        void shouldReturn503WhenProviderFailureIsRetryable() throws Exception {
                when(chatCompletionService.complete(any()))
                                .thenThrow(new RetryableProviderException(
                                                "Provider temporarily unavailable",
                                                "openai",
                                                503,
                                                Duration.ofSeconds(5),
                                                null));

                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + rawApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "mock-model",
                                                  "messages": [
                                                    {"role": "user", "content": "Hello"}
                                                  ]
                                                }
                                                """))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(jsonPath("$.error").value("provider_unavailable"));

                verify(chatCompletionService).complete(any());
        }

        @Test
        void shouldReturn502WhenProviderFailureIsNonRetryable() throws Exception {
                when(chatCompletionService.complete(any()))
                                .thenThrow(new NonRetryableProviderException(
                                                "Invalid provider request",
                                                "openai",
                                                400,
                                                null));

                mockMvc.perform(post("/v1/chat/completions")
                                .header("Authorization", "Bearer " + rawApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "model": "mock-model",
                                                  "messages": [
                                                    {"role": "user", "content": "Hello"}
                                                  ]
                                                }
                                                """))
                                .andExpect(status().isBadGateway())
                                .andExpect(jsonPath("$.error").value("provider_error"));

                verify(chatCompletionService).complete(any());
        }

}
