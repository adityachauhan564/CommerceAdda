# Track 12 Specification: Reliability & Production Readiness (Phase 12)

## Objectives
1. Harden service-to-service HTTP calls in `order-service` and `cart-service` with **Resilience4j** (`@CircuitBreaker`, `@Retry`, graceful error mapping, and Micrometer metrics).
2. Harden `api-gateway` Redis rate limiting (`KeyResolver`, RFC 7807 `429 Too Many Requests` / `Retry-After` handling, automated tests).
3. Implement **Redis caching & invalidation** in `catalog-service` (`CategoryService` and active `ProductService` reads with cache eviction on seller/admin mutations, configurable `CACHE_TYPE` for offline vs Redis runtime).
4. Audit hot-path queries and apply targeted **Flyway DB indexes** plus tuned **HikariCP** connection pool configurations across all 7 JPA services.
5. Enable **OpenTelemetry distributed tracing** (`micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp`), enhance **Prometheus** scrape targets and alert rules (`infrastructure/prometheus/alerts.yml`), and add provisioned **Grafana** dashboards (`infrastructure/grafana/`).
6. Verify **8 failure scenarios** in executable JUnit 5 integration/unit tests, add **Playwright E2E tests** (`frontend/e2e/`), add **`k6` load & spike test scripts** (`scripts/load/`), and document strictly measured, factual verification results in `docs/reliability-report.md`.
