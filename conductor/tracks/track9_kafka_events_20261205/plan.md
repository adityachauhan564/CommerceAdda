# Track 9 Plan: Phase 9 — Kafka Event-Driven Architecture

- [x] Branch `feat/track-9-kafka-events` from synced `main`
- [x] Expand `contracts/common-events` with `KafkaTopics`, `EventTypes`, and versioned v1 event payloads + unit tests
- [x] Add `spring-kafka`, `testcontainers:kafka`, and `common-events` dependencies plus Flyway `outbox_events`/`processed_events` migrations across `order-service`, `inventory-service`, `payment-service`, and `cart-service`
- [x] Implement `FOR UPDATE SKIP LOCKED` Outbox Relays (partition key = `orderId`, `X-Correlation-Id`, Micrometer backlog & publish metrics)
- [x] Implement idempotent `processed_events` Kafka consumers, exponential-backoff retries, and `DeadLetterPublishingRecoverer` (`*.dlq`)
- [x] Update `.github/workflows/ci.yml`, write `docs/kafka-architecture.md` + `docs/README.md`, and add Testcontainers PostgreSQL + Kafka crash-recovery, idempotency, and DLQ integration tests
- [x] Run `mvn -B clean install/test` across `contracts/common-events`, `order-service`, `inventory-service`, `payment-service`, and `cart-service`, and verify zero `CommerceHub` occurrences
