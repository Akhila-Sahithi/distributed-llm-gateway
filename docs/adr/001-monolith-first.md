# ADR 001: Start with a Modular Monolith

- **Status:** Accepted
- **Date:** 2026-11-30

## Context

The LLM Gateway needs to support authentication, API key management, request routing, rate limiting, asynchronous processing and integrations with external LLM providers.

Building all these capabilities as separate microservices from the beginning would introduce unnecessary operational complexity, including service communication, deployment coordination and distributed debugging.

## Decision

We will begin with a modular monolith using Spring Boot.

The application will have clearly separated responsibilities and modules. Components such as PostgreSQL, Redis and Kafka will run as supporting infrastructure.

As the system grows, selected workloads can be extracted into independent services or workers when there is a clear technical reason.

## Consequences

### Benefits

- Easier development and debugging during the initial stages.
- Simpler deployment and testing.
- Clear separation of responsibilities.
- A gradual path towards distributed architecture.

### Trade-offs

- The application initially shares one deployment unit.
- Modules must maintain clear boundaries to avoid tight coupling.
- Scaling individual application modules independently will not initially be possible.

## Future considerations

Kafka-based asynchronous workers and independently scalable services will be introduced in later stages as the project evolves.
