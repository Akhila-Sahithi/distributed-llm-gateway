
package com.akhila.llmgateway.provider;

import com.akhila.llmgateway.provider.config.OpenAiCompatibleProviderProperties;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.provider.exception.ProviderException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.FilterInputStream;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Order(1)
@Component
public class OpenAiCompatibleProvider implements LlmProvider {

    private static final String PROVIDER_NAME = "openai-compatible";
    private static final String COMPLETIONS_PATH = "/chat/completions";

    private final OpenAiCompatibleProviderProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OpenAiCompatibleProvider(
            OpenAiCompatibleProviderProperties properties,
            ObjectMapper objectMapper) {

        this.properties = Objects.requireNonNull(properties);
        this.objectMapper = Objects.requireNonNull(objectMapper);

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
    }

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public String resolveModel(String logicalModel) {
        Objects.requireNonNull(logicalModel, "logicalModel must not be null");

        String model = properties.models().get(logicalModel);

        if (model == null) {
            throw new IllegalArgumentException(
                    "Unsupported model for " + PROVIDER_NAME + ": " + logicalModel);
        }

        return model;
    }

    @Override
    public ChatCompletionResponse complete(ChatCompletionRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        String model = resolveModel(request.model());

        try {
            HttpRequest httpRequest = buildRequest(request, false);

            HttpResponse<String> response = httpClient.send(
                    httpRequest,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw createProviderException(
                        response.statusCode(),
                        response.headers().firstValue("Retry-After").orElse(null),
                        response.body());
            }

            return parseCompletion(response.body(), model);

        } catch (ProviderException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RetryableProviderException(
                    "Provider request was interrupted",
                    PROVIDER_NAME,
                    null,
                    null,
                    exception);
        } catch (HttpTimeoutException exception) {
            throw new RetryableProviderException(
                    "Provider request timed out",
                    PROVIDER_NAME,
                    null,
                    null,
                    exception);
        } catch (IOException exception) {
            throw new RetryableProviderException(
                    "Failed to communicate with provider",
                    PROVIDER_NAME,
                    null,
                    null,
                    exception);
        } catch (Exception exception) {
            throw new NonRetryableProviderException(
                    "Failed to process provider response",
                    PROVIDER_NAME,
                    null,
                    exception);
        }
    }

    @Override
    public void stream(ChatCompletionRequest request, StreamHandler handler) {
        Objects.requireNonNull(handler, "handler must not be null");

        try {
            Objects.requireNonNull(request, "request must not be null");

            String model = resolveModel(request.model());

            HttpRequest httpRequest = buildRequest(request, true);

            HttpResponse<InputStream> response = httpClient.send(
                    httpRequest,
                    HttpResponse.BodyHandlers.ofInputStream());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                try (InputStream body = response.body()) {
                    String errorBody = new String(
                            body.readAllBytes(),
                            StandardCharsets.UTF_8);

                    throw createProviderException(
                            response.statusCode(),
                            response.headers().firstValue("Retry-After").orElse(null),
                            errorBody);
                }
            }

            try (InputStream body = new IdleTimeoutInputStream(
                    response.body(),
                    properties.streamIdleTimeout())) {
                readStream(body, model, handler);
            }

        } catch (ProviderException exception) {
            handler.onError(exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            handler.onError(new RetryableProviderException(
                    "Provider stream was interrupted",
                    PROVIDER_NAME,
                    null,
                    null,
                    exception));
        } catch (IOException exception) {
            String message = exception instanceof SocketTimeoutException
                    || exception instanceof HttpTimeoutException
                            ? "Provider stream timed out"
                            : "Provider streaming connection failed";

            handler.onError(new RetryableProviderException(
                    message,
                    PROVIDER_NAME,
                    null,
                    null,
                    exception));
        } catch (Exception exception) {
            handler.onError(new NonRetryableProviderException(
                    "Failed to process provider stream",
                    PROVIDER_NAME,
                    null,
                    exception));
        }
    }

    private HttpRequest buildRequest(
            ChatCompletionRequest request,
            boolean streaming) {

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("model", resolveModel(request.model()));

        List<Map<String, String>> messages = new ArrayList<>();

        for (ChatMessage message : request.messages()) {
            messages.add(Map.of(
                    "role", message.role().name().toLowerCase(Locale.ROOT),
                    "content", message.content()));
        }

        body.put("messages", messages);

        if (request.temperature() != null) {
            body.put("temperature", request.temperature());
        }

        if (request.maxTokens() != null) {
            body.put("max_tokens", request.maxTokens());
        }

        body.put("stream", streaming);

        if (streaming) {
            body.put("stream_options", Map.of("include_usage", true));
        }

        try {
            String json = objectMapper.writeValueAsString(body);

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint()))
                    .timeout(properties.requestTimeout())
                    .header("Content-Type", "application/json")
                    .header("Accept", streaming
                            ? "text/event-stream"
                            : "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json));

            if (!properties.apiKey().isBlank()) {
                builder.header("Authorization", "Bearer " + properties.apiKey());
            }

            return builder.build();

        } catch (Exception exception) {
            throw new NonRetryableProviderException(
                    "Failed to build provider request",
                    PROVIDER_NAME,
                    null,
                    exception);
        }
    }

    private ChatCompletionResponse parseCompletion(
            String json,
            String model) {

        try {
            JsonNode root = objectMapper.readTree(json);

            String content = root.path("choices")
                    .path(0)
                    .path("message")
                    .path("content")
                    .asString(null);

            if (content == null) {
                throw new IllegalArgumentException(
                        "Provider response does not contain completion content");
            }

            return new ChatCompletionResponse(
                    content,
                    root.path("model").asString(model),
                    parseUsage(root.path("usage")));

        } catch (Exception exception) {
            throw new NonRetryableProviderException(
                    "Invalid provider completion response",
                    PROVIDER_NAME,
                    null,
                    exception);
        }
    }

    private void readStream(
            InputStream input,
            String model,
            StreamHandler handler) throws IOException {

        Optional<TokenUsage> usage = Optional.empty();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {

            String line;

            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }

                String data = line.substring(5).trim();

                if (data.isEmpty()) {
                    continue;
                }

                if ("[DONE]".equals(data)) {
                    break;
                }

                JsonNode root = objectMapper.readTree(data);

                JsonNode choices = root.path("choices");

                if (choices.isArray() && !choices.isEmpty()) {
                    String content = choices.path(0)
                            .path("delta")
                            .path("content")
                            .asString(null);

                    if (content != null && !content.isEmpty()) {
                        handler.onChunk(content);
                    }
                }

                Optional<TokenUsage> eventUsage = parseUsage(root.path("usage"));

                if (eventUsage.isPresent()) {
                    usage = eventUsage;
                }
            }
        } catch (ProviderException exception) {
            throw exception;
        } catch (IOException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new NonRetryableProviderException(
                    "Invalid provider streaming response",
                    PROVIDER_NAME,
                    null,
                    exception);
        }

        handler.onComplete(usage);
    }

    private Optional<TokenUsage> parseUsage(JsonNode usage) {
        if (usage.isMissingNode() || usage.isNull()) {
            return Optional.empty();
        }

        JsonNode prompt = usage.path("prompt_tokens");
        JsonNode completion = usage.path("completion_tokens");
        JsonNode total = usage.path("total_tokens");

        if (!prompt.isIntegralNumber()
                || !completion.isIntegralNumber()
                || !total.isIntegralNumber()) {
            return Optional.empty();
        }

        return Optional.of(new TokenUsage(
                prompt.intValue(),
                completion.intValue(),
                total.intValue()));
    }

    private ProviderException createProviderException(
            int statusCode,
            String retryAfterHeader,
            String responseBody) {

        String message = "Provider returned HTTP " + statusCode;

        if (statusCode == 429 || statusCode == 408 || statusCode >= 500) {
            Duration retryAfter = parseRetryAfter(retryAfterHeader);

            return new RetryableProviderException(
                    message,
                    PROVIDER_NAME,
                    statusCode,
                    retryAfter,
                    null);
        }

        return new NonRetryableProviderException(
                message,
                PROVIDER_NAME,
                statusCode,
                null);
    }

    private Duration parseRetryAfter(String value) {
        if (value == null) {
            return null;
        }

        try {
            long seconds = Long.parseLong(value.trim());
            return seconds >= 0 ? Duration.ofSeconds(seconds) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static final ScheduledExecutorService STREAM_TIMEOUT_EXECUTOR = Executors
            .newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "provider-stream-timeout");
                thread.setDaemon(true);
                return thread;
            });

    private final class IdleTimeoutInputStream extends FilterInputStream {

        private final Duration idleTimeout;
        private volatile boolean timedOut;

        private IdleTimeoutInputStream(InputStream input, Duration idleTimeout) {
            super(input);
            this.idleTimeout = idleTimeout;
        }

        @Override
        public int read() throws IOException {
            return readWithTimeout(super::read);
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            return readWithTimeout(() -> super.read(bytes, offset, length));
        }

        private int readWithTimeout(IoRead operation) throws IOException {
            if (timedOut) {
                throw createTimeoutException(null);
            }

            ScheduledFuture<?> timeoutTask = STREAM_TIMEOUT_EXECUTOR.schedule(
                    () -> {
                        timedOut = true;
                        try {
                            in.close();
                        } catch (IOException ignored) {
                            // The timeout is reported by the blocked read.
                        }
                    },
                    idleTimeout.toNanos(),
                    TimeUnit.NANOSECONDS);

            try {
                int result = operation.read();

                if (timedOut) {
                    throw createTimeoutException(null);
                }

                return result;

            } catch (IOException exception) {
                if (timedOut) {
                    throw createTimeoutException(exception);
                }
                throw exception;

            } finally {
                timeoutTask.cancel(false);
            }
        }

        private SocketTimeoutException createTimeoutException(Throwable cause) {
            SocketTimeoutException exception = new SocketTimeoutException(
                    "Provider stream idle timeout exceeded");

            if (cause != null) {
                exception.initCause(cause);
            }

            return exception;
        }

        @FunctionalInterface
        private interface IoRead {
            int read() throws IOException;
        }
    }

    private String endpoint() {
        return properties.baseUrl().replaceAll("/+$", "")
                + COMPLETIONS_PATH;
    }
}
