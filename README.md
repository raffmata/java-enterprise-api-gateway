# Resilient Enterprise API & Outbox Gateway (Java / Spring Boot)

A production-oriented Java 17 / Spring Boot REST integration gateway implementing enterprise resilience patterns: **idempotent request replay** (Redis model), **atomic transactional outbox persistence** (PostgreSQL & MySQL schemas), **broker outage recovery**, and **Dead-Letter Queue (DLQ) routing** (RabbitMQ model).

## Architecture Overview

![Architecture](docs/architecture.svg)

### Key Engineering Highlights
* **Idempotency Guard (`TransactionGatewayService.java`):** Computes a SHA-256 hash of canonical payloads against the `Idempotency-Key` header. Identical retries safely replay (`200 OK`, `X-Idempotent-Replay: true`) with zero duplicate side effects; conflicting payloads return `409 Conflict`.
* **Transactional Outbox & DLQ Recovery (`POST /api/v1/outbox/relay`):** Guarantees zero lost events during RabbitMQ outages by retaining `PENDING` records in storage and transitioning events that exceed `MAX_OUTBOX_ATTEMPTS` to `DEAD_LETTERED`.
* **Dual Production SQL Migrations (`sql/postgresql/` & `sql/mysql/`):** Production-ready DDL scripts with unique idempotency indexes and partial/composite outbox polling indexes.
* **Automated Spring Boot Test Suite & CI (`TransactionGatewayControllerTest.java`):** End-to-end `MockMvc` verification covering creation, idempotent replay, payload conflict, validation errors, broker outage queueing, and DLQ transition via GitHub Actions.

## Build & Test

```bash
mvn -B verify
```
