# Distributed LLM Gateway

A production-oriented Java backend gateway that provides a centralized infrastructure layer for applications interacting with LLM providers.

The project focuses on backend engineering: secure API access, distributed rate limiting, provider reliability, request handling, and application observability.

## The Problem

Integrating an external API is relatively straightforward. Building a reliable backend around it is not.

Applications need infrastructure to handle:

- Secure authentication and API key management.
- Usage controls and distributed rate limiting.
- Provider failures, timeouts, and transient errors.
- Consistent request handling and error responses.
- Monitoring application performance and provider reliability.

Implementing these capabilities independently in every application leads to duplicated logic and operational complexity.

## Our Solution

The Distributed LLM Gateway provides a centralized backend layer between client applications and LLM providers.

Current capabilities include:

- **API-key authentication:** Secure API access using generated, hashed API keys.
- **Provider abstraction:** A common interface for integrating different LLM providers.
- **Request routing:** Resolve logical models to their configured providers.
- **Distributed rate limiting:** Redis-backed atomic request counters with automatic expiry.
- **Fault tolerance:** Configurable provider timeouts and bounded retries for transient failures.
- **Streaming:** Support for streaming provider responses.
- **Observability:** Micrometer metrics exported to Prometheus.

## Architecture

The application currently follows a modular monolith architecture, with PostgreSQL and Redis providing shared infrastructure.

```text
             Client Applications
                     |
                     v
             +-------------------+
             |    API Gateway    |
             |    Spring Boot    |
             +-------------------+
                     |
          +----------+-----------+
          |          |           |
          v          v           v
      PostgreSQL   Redis     Provider Layer
      Persistence  Rate          |
                  Limiting       v
                            LLM Providers
                                  |
                                  v
                           Provider Responses

             Observability
                   |
                   v
             Micrometer
                   |
                   v
              Prometheus
```

The architecture prioritizes clear separation of responsibilities without introducing premature microservice complexity.

## Technology Stack

| Technology      | Purpose                                           |
| --------------- | ------------------------------------------------- |
| Java 21         | Backend development                               |
| Spring Boot     | REST APIs, dependency injection and configuration |
| Spring Security | API-key authentication and request security       |
| PostgreSQL      | Persistent data storage                           |
| Flyway          | Database schema versioning                        |
| Redis           | Distributed rate limiting                         |
| Micrometer      | Application metrics                               |
| Prometheus      | Metrics collection and querying                   |
| Docker Compose  | Local infrastructure                              |
| JUnit           | Automated testing                                 |
| Testcontainers  | Integration testing with real infrastructure      |
| WireMock        | External provider API testing                     |
| GitHub Actions  | Continuous integration                            |

## Engineering Focus

This project explores practical Java backend and distributed systems concepts:

- REST API design and request validation.
- Secure API-key generation, hashing and authentication.
- Database schema design and transaction management.
- Redis-backed distributed rate limiting.
- Atomic operations using Redis Lua scripts.
- Provider abstraction and request routing.
- Retry policies, timeouts and failure handling.
- Streaming API responses.
- Integration testing with PostgreSQL and Redis.
- Application metrics and observability.

## Provider Reliability

The gateway supports bounded retries for synchronous provider requests.

- Retries only transient provider failures (`RetryableProviderException`).
- Does not retry non-retryable provider failures.
- Uses configurable exponential backoff.
- Respects an optional provider `Retry-After` duration, capped by the configured maximum backoff.
- The maximum attempt count includes the initial request.

Default retry configuration:

| Property                                 | Default | Description                                         |
| ---------------------------------------- | ------- | --------------------------------------------------- |
| `app.providers.retry.max-attempts`       | `3`     | Maximum total attempts, including the first request |
| `app.providers.retry.initial-backoff`    | `200ms` | Initial delay before retrying                       |
| `app.providers.retry.backoff-multiplier` | `2.0`   | Exponential backoff multiplier                      |
| `app.providers.retry.max-backoff`        | `2s`    | Maximum retry delay                                 |

## Distributed Rate Limiting

Redis is used to enforce request limits across gateway instances.

Current implementation:

- Identifies callers using their authenticated API-key database identity.
- Uses atomic Redis operations through a Lua script.
- Implements a first-request-anchored fixed-window algorithm.
- Sets an expiry when the counter is first created.
- Returns HTTP `429 Too Many Requests` when the configured limit is exceeded.
- Returns a `Retry-After` response header.

Default configuration:

| Property                      | Default |
| ----------------------------- | ------- |
| `app.rate-limit.enabled`      | `true`  |
| `app.rate-limit.max-requests` | `10`    |
| `app.rate-limit.window`       | `60s`   |

Rate limiting currently applies to `POST /v1/chat/completions`.

## Application Metrics

The gateway uses Spring Boot Actuator and Micrometer to record application-level metrics.

### Available Metrics

| Metric                   | Type    | Description                                     |
| ------------------------ | ------- | ----------------------------------------------- |
| `gateway.chat.requests`  | Counter | Successful and failed chat-completion requests  |
| `gateway.chat.duration`  | Timer   | Chat-completion request processing duration     |
| `gateway.provider.calls` | Counter | Final success or failure of provider operations |

Micrometer converts metric names into Prometheus-compatible names. For example:

| Micrometer name          | Prometheus name                 |
| ------------------------ | ------------------------------- |
| `gateway.chat.requests`  | `gateway_chat_requests_total`   |
| `gateway.chat.duration`  | `gateway_chat_duration_seconds` |
| `gateway.provider.calls` | `gateway_provider_calls_total`  |

### Metric Tags

- `outcome`: `success` or `failure`.
- `provider`: Stable provider identifier, such as `mock` or `openai`.

Metrics deliberately exclude API keys, request IDs, prompts and user content to avoid exposing sensitive information and creating unbounded metric cardinality.

### Implementation Notes

- Chat request metrics are recorded by `ChatCompletionService`.
- Provider operation metrics are recorded by `ProviderRetryExecutor`.
- Provider metrics count the final outcome after retries, rather than counting every individual retry attempt.
- Metrics are recorded through Micrometer's `MeterRegistry`.
- Tests use `SimpleMeterRegistry` to verify metric values.

## Prometheus Integration

Prometheus collects metrics exposed by the Spring Boot application.

### Configuration

The Prometheus registry is included as a runtime dependency:

```groovy
runtimeOnly 'io.micrometer:micrometer-registry-prometheus'
```

The application exposes the authenticated Prometheus endpoint at:

```text
http://localhost:8080/prometheus
```

The endpoint requires a valid API key.

### Local Setup

1. Configure your application environment:

```bash
cp .env.example .env
```

Fill in the required environment variables in `.env`.

2. Load the environment variables:

```bash
set -a
source .env
set +a
```

3. Start the application infrastructure:

```bash
docker compose up -d
```

4. Start the Spring Boot application:

```bash
./gradlew bootRun
```

5. Create a separate monitoring API key through the application's API-key persistence flow. Store the raw key locally at:

```text
secrets/prometheus-api-key
```

Ensure the file is excluded from Git and has restricted permissions:

```bash
chmod 600 secrets/prometheus-api-key
```

Never commit the raw API key.

6. Configure `prometheus/prometheus.yml`:

```yaml
global:
  scrape_interval: 15s

scrape_configs:
  - job_name: "llm-gateway"
    metrics_path: "/prometheus"
    static_configs:
      - targets:
          - "host.docker.internal:8080"
    authorization:
      type: Bearer
      credentials_file: /etc/prometheus/secrets/api-key
```

The Docker Compose Prometheus service mounts the configuration and monitoring API key into the container.

7. Start Prometheus:

```bash
docker compose up -d prometheus
```

8. Open the Prometheus interface:

[http://localhost:9090](http://localhost:9090)

Check the scrape target:

[http://localhost:9090/targets](http://localhost:9090/targets)

The `llm-gateway` target should report `UP`.

### Useful PromQL Queries

Total chat requests:

```promql
gateway_chat_requests_total
```

Chat request duration count:

```promql
gateway_chat_duration_seconds_count
```

Average chat request duration over five minutes:

```promql
rate(gateway_chat_duration_seconds_sum[5m])
/
rate(gateway_chat_duration_seconds_count[5m])
```

Provider calls:

```promql
gateway_provider_calls_total
```

Chat request failure rate:

```promql
rate(gateway_chat_requests_total{outcome="failure"}[5m])
```

Prometheus currently scrapes the application every 15 seconds.

**Security note:** The monitoring key is a separate API key, but the current authentication model does not yet implement endpoint-specific API-key permissions or read-only scopes.

## Getting Started

### Prerequisites

- Java 21
- Docker Desktop
- Git

### Clone the repository

```bash
git clone https://github.com/Akhila-Sahithi/distributed-llm-gateway.git

cd distributed-llm-gateway
```

### Configure environment variables

```bash
cp .env.example .env
```

Configure the required PostgreSQL credentials and application bootstrap token.

### Start infrastructure

```bash
docker compose up -d
```

### Load environment variables and start Spring Boot

```bash
set -a
source .env
set +a

./gradlew bootRun
```

### Check application health

```bash
curl http://localhost:8080/health
```

### Run tests

```bash
./gradlew clean build
```

## Project Direction

The project prioritizes backend engineering depth over adding unnecessary infrastructure.

Potential future improvements include:

- Grafana dashboards for operational visibility.
- More provider integrations and routing policies.
- Usage tracking and token accounting.
- API-key scopes and permissions.
- Improved provider-level reliability and fallback strategies.
- Distributed tracing.

Kafka-based asynchronous workers, Kubernetes and multi-region deployment are outside the current project milestone.

## Why This Project?

**Reliable applications need more than external APIs — they need reliable backend infrastructure.**

This project demonstrates how Java, Spring Boot, PostgreSQL, Redis and observability tools can be combined to build a secure and resilient backend platform.

The emphasis is on understanding architectural decisions, distributed systems trade-offs, failure handling, testing and production-oriented engineering.

## License

MIT License. See [LICENSE](LICENSE) for details.
