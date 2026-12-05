# Track 10 Plan: Phase 10 — Notification Service

- [x] Branch `feat/track-10-notification-service` from synced `main`
- [x] Add `common-events`, `spring-kafka`, JJWT, and Testcontainers dependencies + Flyway `notifications`, `notification_preferences`, and `processed_events` schema
- [x] Implement domain entities, repositories, user preferences, pluggable `EmailSender` adapter, and isolated `NotificationDispatchService`
- [x] Implement idempotent Kafka consumer listeners across order/payment/notification topics with exponential-backoff retry and `<topic>.dlq` routing
- [x] Implement JWT/RBAC security config, RFC 7807 `ProblemDetail` exception handler, `CorrelationIdFilter`, and `/api/v1/notifications/**` + `/api/v1/admin/notifications/**` controllers
- [x] Add unit/integration tests (MockMvc + Testcontainers Postgres & Kafka for delivery history, IDOR, preference opt-out, idempotency, email failure isolation, and DLQ) + docs (`docs/notification-service.md`, `contracts/openapi/notification-api.md`, `docs/README.md`)
- [x] Run `mvn -f services/notification-service/pom.xml -B clean test` and verify zero `CommerceHub` occurrences
