# Track 7 Plan: Phase 7 — Order Service & Orchestrated Saga

- [x] Branch `feat/track-7-order-service` from synced `main`
- [x] Configure `order-service` Maven dependencies, `application.yml`, `V2__order_schema.sql`, and JWT RBAC/ProblemDetail security
- [x] Implement domain entities, repositories, downstream HTTP clients (`CatalogClient`, `CartClient`, `IdentityClient`, `InventoryClient`, `PaymentClient`), and pricing snapshot calculator
- [x] Implement `OrderCheckoutService`, `OrderSagaOrchestrator`, `SagaRecoveryScheduler`, and customer/seller/admin controllers
- [x] Add unit tests and PostgreSQL 16 Testcontainers + HTTP stub Saga recovery integration tests
- [x] Write `docs/order-saga.md` and `contracts/openapi/order-api.md`, and update `docs/README.md`
- [x] Run `mvn -B clean test` for `order-service` and verify zero `CommerceHub` occurrences
