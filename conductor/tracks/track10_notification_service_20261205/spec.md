# Track 10 Specification: Phase 10 — Notification Service

Build an independent, asynchronously decoupled **Notification Service** (`notification-service`, port `8087`, database `notification_db`) adhering to `FR-10` and `NFR-04`:
- Consume `commerceadda.order.confirmed`, `commerceadda.order.cancelled`, `commerceadda.payment.succeeded`, `commerceadda.payment.failed`, `commerceadda.payment.refunded`, and `commerceadda.notification.requested` idempotently using `processed_events`.
- Route retries with exponential backoff and poison-pill / exhausted failures locally to `<topic>.dlq` without ever emitting failures back to `order-service` or rolling back completed orders.
- Persist in-app notifications, email delivery records (via pluggable `EmailSender` adapter), and user `notification_preferences` in `notification_db`.
- Expose authenticated customer APIs (`/api/v1/notifications/**` for paginated history, unread count, mark-read, read-all, preferences GET/PUT with strict IDOR protection) and staff/admin APIs (`/api/v1/admin/notifications/**` for delivery audit logs and manual notification triggers) using RFC 7807 `ProblemDetail` errors and `X-Correlation-Id` propagation.
- Document architecture and API contract (`docs/notification-service.md`, `contracts/openapi/notification-api.md`) and verify with Testcontainers PostgreSQL 16 + Apache Kafka (`apache/kafka-native:3.8.0`) integration tests covering security/IDOR, preference suppression, Kafka idempotency, email provider failure isolation, and DLQ routing.
