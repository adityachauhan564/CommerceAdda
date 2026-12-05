# Track 12 Plan: Reliability & Production Readiness (Phase 12)

- [x] Branch `feat/track-12-reliability` from synced `main` and initialize Track 12 governance
- [x] **Phase 1 — Resilience4j & Gateway Rate Limiting:** Wire Resilience4j CircuitBreaker + Retry across `order-service` and `cart-service` sync clients; verify `api-gateway` per-route rate limit key resolution & `429` handling with automated tests
- [x] **Phase 2 — Redis Cache Invalidation, DB Indexes & HikariCP:** Add Redis caching & write-invalidation in `catalog-service`, tune HikariCP across all 7 JPA services, and add audited hot-path Flyway DB indexes
- [x] **Phase 3 — Observability (OpenTelemetry, Prometheus & Grafana):** Configure OTel tracing & MDC correlation/trace logging across `api-gateway` and services, add Prometheus alerts (`alerts.yml`), and provision Grafana dashboards (`docker-compose.yml`)
- [x] **Phase 4 — 8 Failure Scenarios Test Suite:** Verify and fill test coverage for all 8 documented CommerceAdda failure scenarios (`mvn test` green across every module)
- [x] **Phase 5 — Playwright E2E, k6 Scripts & Factual Reliability Report:** Implement and run Playwright E2E suite in `frontend/e2e/`, add runnable `k6` load scripts in `scripts/load/`, author `docs/reliability-report.md`, and run complete `CommerceHub` zero-hit + Maven + pnpm verification gates
