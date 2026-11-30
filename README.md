# Distributed LLM Gateway

A distributed backend gateway for integrating multiple Large Language Model (LLM) providers through a unified API.

The goal of this project is to build a reliable, scalable backend infrastructure layer that manages LLM requests, authentication, rate limiting, caching, resilience, asynchronous processing, and observability.

**Status:** Under active development

## Project Goals

The gateway is being developed to provide:

- A unified interface for multiple LLM providers.
- API key-based authentication and access control.
- Distributed rate limiting and response caching.
- Resilient provider communication with retries and fallbacks.
- Asynchronous request processing using Kafka.
- Reliable background workers and job execution.
- Monitoring, tracing, and performance analysis.

## Technology Stack

| Component               | Technology     |
| ----------------------- | -------------- |
| Language                | Java 21        |
| Framework               | Spring Boot    |
| Build tool              | Gradle         |
| Database                | PostgreSQL     |
| Database migrations     | Flyway         |
| Cache and rate limiting | Redis          |
| Messaging               | Apache Kafka   |
| Containerization        | Docker Compose |
| Testing                 | JUnit          |

## Architecture

The project starts as a modular Spring Boot application. Supporting infrastructure runs through Docker Compose.

```text
                 Client Applications
                         |
                         v
                Spring Boot Gateway
                         |
             +-----------+-----------+
             |           |           |
             v           v           v
         PostgreSQL    Redis       Kafka
          Database     Cache      Messaging
```

The architecture will evolve as authentication, provider integrations, distributed rate limiting, asynchronous workers, and observability are implemented.

## Current Implementation

- [x] Spring Boot application initialized.
- [x] Java 21 and Gradle configured.
- [x] PostgreSQL integration.
- [x] Docker Compose setup for PostgreSQL, Redis, and Kafka.
- [x] Spring Boot health monitoring.
- [x] Flyway database migrations.
- [ ] User authentication and API key management.
- [ ] LLM provider integrations.
- [ ] Distributed rate limiting.
- [ ] Response caching.
- [ ] Asynchronous job processing.
- [ ] Observability and performance testing.

## Running Locally

### Prerequisites

- Java 21
- Docker Desktop
- Git

### 1. Clone the repository

```bash
git clone https://github.com/Akhila-Sahithi/distributed-llm-gateway.git
cd distributed-llm-gateway
```

### 2. Configure environment variables

Create a local `.env` file using the project's required PostgreSQL configuration.

Do not commit `.env` or publish credentials.

### 3. Start infrastructure

```bash
docker compose up -d
```

### 4. Load environment variables

On macOS/Linux:

```bash
set -a
source .env
set +a
```

### 5. Run the application

```bash
./gradlew bootRun
```

The Spring Boot application runs on port `8080`.

## Health Check

The application exposes its health endpoint through Spring Boot Actuator:

```text
http://localhost:8080/actuator/health
```

## Project Roadmap

The project is being developed incrementally:

- **M0:** Infrastructure and project setup.
- **M1:** Authentication and API key management.
- **M2:** LLM provider abstraction and synchronous API.
- **M3:** Distributed rate limiting.
- **M4:** Response caching.
- **M5:** Resilience and fault tolerance.
- **M6–M8:** Asynchronous jobs, workers, retries, and dead-letter queues.
- **M9:** Observability.
- **M10:** Docker, Kubernetes, and CI/CD.
- **M11:** Load testing and performance analysis.

## Development Approach

The project follows incremental development with Git commits, small pull requests, automated testing, and Architecture Decision Records (ADRs) for significant engineering decisions.
