# Track 8 Specification: Phase 8 — Payment Service

Implement `services/payment-service` (`:8086`, `payment_db`) for **CommerceAdda**:
- **Schema & State Machine:** Flyway `V2__payment_schema.sql` (`payments`, `payment_attempts`, `webhook_events`, `outbox_events`), strict payment lifecycle (`CREATED`, `PROCESSING`, `SUCCEEDED`, `FAILED`, `UNKNOWN`, `REFUNDED`), optimistic locking (`@Version`), and `idempotency_key` + `request_hash` enforcement.
- **Simulated Provider & Reconciliation:** Deterministic `SimulatedPaymentProvider` supporting `SUCCEEDED`, `FAILED`, `UNKNOWN` (timeout/ambiguous), and async settlement modes; scheduled `PaymentReconciliationScheduler` + admin `/reconcile` endpoint to resolve `UNKNOWN` outcomes cleanly without duplicate charges.
- **Signed Webhooks & Refunds:** `POST /api/v1/webhooks/payments` protected by raw-body HMAC-SHA256 `X-Webhook-Signature` constant-time verification and `provider_event_id` replay deduplication; `POST /api/v1/payments/{paymentId}/refund` transitioning `SUCCEEDED -> REFUNDED`.
- **RBAC, Tests & Docs:** Customer IDOR checks on `/api/v1/payments/orders/{orderId}`, `ADMIN`/`OPERATIONS`/`SYSTEM` guards on intents/refunds/monitoring, RFC 7807 `ProblemDetail` + `X-Correlation-Id`, unit tests, PostgreSQL 16 Testcontainers integration tests, `docs/payment-service.md`, and `contracts/openapi/payment-api.md`.
