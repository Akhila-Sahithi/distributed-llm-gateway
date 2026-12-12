# Distributed LLM Gateway

A production-oriented backend gateway designed to simplify how applications interact with Large Language Models (LLMs).

The goal is to build a centralized infrastructure layer that handles authentication, API key management, request routing, rate limiting, caching, and asynchronous processing — making AI applications more secure, reliable, and scalable.

## The Problem

Integrating an LLM into an application is relatively straightforward. Building a reliable system around it is not.

As AI applications grow, developers face challenges such as:

- Managing authentication and API access securely.
- Controlling usage and preventing excessive requests.
- Handling provider failures, timeouts, and rate limits.
- Reducing latency and unnecessary API costs.
- Processing long-running workloads efficiently.
- Monitoring requests across backend components.

Implementing these capabilities independently in every application leads to duplicated logic and increased complexity.

## Our Solution

The Distributed LLM Gateway provides a centralized layer between client applications and LLM providers.

It aims to provide:

- **Centralized Authentication:** Secure user authentication and API key management.
- **Intelligent Request Routing:** Route requests across multiple LLM providers.
- **Rate Limiting:** Enforce usage policies and protect resources.
- **Caching:** Reduce repeated requests and improve response times.
- **Fault Tolerance:** Handle failures through retries, timeouts, and fallback strategies.
- **Asynchronous Processing:** Use event-driven workers for long-running workloads.
- **Observability:** Track requests and monitor system health.

## Architecture

The system starts as a modular monolith, with supporting infrastructure designed to enable distributed processing as the application evolves.

```text
              Client Applications
                      |
                      v
             +-------------------+
             |   LLM Gateway     |
             |    Spring Boot    |
             +-------------------+
                      |
          +-----------+-----------+
          |           |           |
          v           v           v
      PostgreSQL    Redis       Kafka
      Persistence   Cache      Messaging
                                  |
                                  v
                                Workers
                                  |
                                  v
                             LLM Providers
```

The architecture prioritizes clear separation of responsibilities while avoiding premature microservice complexity.

## Technology Stack

| Technology             | Purpose                                           |
| ---------------------- | ------------------------------------------------- |
| Java 21                | Backend development                               |
| Spring Boot            | REST APIs, security and application configuration |
| PostgreSQL             | Persistent data storage                           |
| Flyway                 | Database schema versioning                        |
| Redis                  | Caching and distributed rate limiting             |
| Spring Security        | Authentication and authorization                  |
| JUnit + Testcontainers | Automated integration testing                     |
| Docker Compose         | Local infrastructure                              |
| GitHub Actions         | Continuous integration                            |

## Engineering Focus

Beyond building REST APIs, this project explores practical distributed backend engineering:

- API design and secure authentication
- Database design and transaction management
- Distributed caching and rate limiting
- Provider reliability: retries, timeouts, idempotency, and failure handling
- Integration testing with real infrastructure
- Observability and production deployment

## Provider Reliability

The gateway supports bounded retries for synchronous provider requests.

- Retries only transient provider failures (`RetryableProviderException`).
- Does not retry non-retryable provider failures.
- Uses configurable exponential backoff.
- Respects the provider's optional `Retry-After` duration, capped by the configured maximum backoff.
- The maximum attempt count includes the initial request.

Default retry configuration:

| Property                                 | Default | Description                                         |
| ---------------------------------------- | ------- | --------------------------------------------------- |
| `app.providers.retry.max-attempts`       | `3`     | Maximum total attempts, including the first request |
| `app.providers.retry.initial-backoff`    | `200ms` | Initial delay before retrying                       |
| `app.providers.retry.backoff-multiplier` | `2.0`   | Exponential backoff multiplier                      |
| `app.providers.retry.max-backoff`        | `2s`    | Maximum retry delay                                 |

## Getting Started

**Prerequisites:** Java 21 and Docker.

1. Clone the repository:

```bash
git clone https://github.com/Akhila-Sahithi/distributed-llm-gateway.git
cd distributed-llm-gateway
```

2. Configure environment variables:

```bash
cp .env.example .env
```

3. Start infrastructure:

```bash
docker compose up -d
```

**Redis connection**

Redis runs locally through Docker Compose and is used as shared infrastructure for distributed rate limiting.

The default Spring Boot connection is `localhost:6379`.

You can override these values using `REDIS_HOST` and `REDIS_PORT` environment variables.

To verify Redis is running:

````bash
docker compose exec redis redis-cli ping

4. Run the application:

```bash
# Load environment variables
set -a
source .env
set +a

# Start Spring Boot
./gradlew bootRun
````

5. Check application health:

```bash
curl http://localhost:8080/health
```

Run tests:

```bash
./gradlew clean build
```

## Project Direction

Future directions beyond the current project milestone include:

- Multiple LLM provider integrations and model routing
- Usage tracking and token accounting
- Distributed rate limiting and caching
- Kafka-based asynchronous workers
- RAG and vector search capabilities
- Kubernetes deployment and horizontal scaling
- Distributed tracing and production observability

## Application Metrics

The gateway uses Spring Boot Actuator and Micrometer to record application-level metrics.

### Available Metrics

| Metric                   | Type    | Description                                              |
| ------------------------ | ------- | -------------------------------------------------------- |
| `gateway.chat.requests`  | Counter | Number of successful and failed chat-completion requests |
| `gateway.chat.duration`  | Timer   | Time spent processing chat-completion requests           |
| `gateway.provider.calls` | Counter | Final success or failure of provider operations          |

### Metric Tags

- `outcome`: `success` or `failure`
- `provider`: Stable provider identifier, such as `mock` or `openai`

Metrics deliberately exclude API keys, request IDs, prompts, and user content to avoid sensitive data exposure and unbounded metric cardinality.

### Implementation Notes

- Chat request metrics are recorded by `ChatCompletionService`.
- Provider operation metrics are recorded by `ProviderRetryExecutor`.
- Provider metrics count the final outcome after retries, rather than counting every individual retry attempt.
- Metrics are recorded through Micrometer's `MeterRegistry`.
- Tests use `SimpleMeterRegistry` to verify metric values without requiring an external monitoring service.

Prometheus export and Grafana dashboards are planned as separate observability improvements.

## Why This Project?

**AI applications need more than models — they need reliable infrastructure.**

This project explores how backend and distributed systems principles can be applied to build the infrastructure that makes AI applications secure, efficient, and production-ready.

## License

MIT License. See [LICENSE](LICENSE) for details.
