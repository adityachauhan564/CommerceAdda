# Track 8 Plan: Phase 8 — Payment Service

- [x] Branch `feat/track-8-payment-service` from synced `main`
- [x] Configure `payment-service` Maven dependencies, `application.yml`, `V2__payment_schema.sql`, and JWT RBAC/ProblemDetail security
- [x] Implement payment entities, repositories, `SimulatedPaymentProvider`, HMAC-SHA256 webhook verifier, and reconciliation service/scheduler
- [x] Implement `/api/v1/payments/**`, `/api/v1/webhooks/payments`, and `/api/v1/admin/payments/**` controllers
- [x] Add unit tests and PostgreSQL 16 Testcontainers integration tests (idempotency, `UNKNOWN` reconciliation, refunds, HMAC webhook & replay protection)
- [x] Write `docs/payment-service.md` and `contracts/openapi/payment-api.md`, and update `docs/README.md`
- [x] Run `mvn -B clean test` for `payment-service` and verify zero `CommerceHub` occurrences
