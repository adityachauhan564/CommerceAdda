# CommerceAdda — Reliability & Production Readiness Report (`Phase 12`)

This report documents the implemented reliability controls, observability infrastructure, and **observed verification results** from Track 12 (`feat/track-12-reliability`). No unexecuted runtime metrics are fabricated.

---

## 1. Fault Tolerance & Traffic Controls Implemented

| Layer | Implementation | Configuration / Policy |
| :--- | :--- | :--- |
| **API Gateway Rate Limiting** | `RedisRateLimitGatewayFilterFactory` + `RateLimiterConfig` (`userOrIpKeyResolver`) | Per-route token buckets in Redis (`auth`: 5/s replenish, 10 burst; `orders`/`payments`: 20/s, 40 burst; `catalog`: 60/s, 120 burst); returns RFC 7807 `429` JSON; fails open when Redis is unreachable. |
| **Order & Cart Circuit Breakers & Retries** | `ResilientClientExecutor` (`resilience4j-spring-boot3:2.2.0`) across `order-service` (`CatalogClient`, `CartClient`, `IdentityClient`, `InventoryClient`, `PaymentClient`) & `cart-service` (`CatalogClient`, `InventoryClient`) | Sliding window `10` calls, `minimumNumberOfCalls: 5`, `failureRateThreshold: 50%`, `waitDurationInOpenState: 15s`, `permittedNumberOfCallsInHalfOpenState: 3`; read-only calls retry `3` times (`150ms` backoff on `ResourceAccessException` / `HttpServerErrorException`); non-idempotent payment/reservation writes do not blind-retry and fail safely to `UNKNOWN` / `UNAVAILABLE` / `TRANSIENT_ERROR`. `ApiException` & `4xx` responses are ignored. |
| **Catalog Redis Cache & Invalidation** | `CatalogCacheConfig`, `CategoryService`, `ProductService` | `@Cacheable` on `categories` (`active` and `categoryBySlug`) and `productBySlug`; `@CacheEvict` / `@Caching(evict = ...)` on category mutations, product create/update/activation, images, and attributes. Typed Jackson serializers with 5-minute TTL (`commerceadda:catalog:` prefix) when `CACHE_TYPE=redis`, falling back cleanly to `simple` cache for unit/offline testing. |
| **Database Connection Pooling (HikariCP)** | All 7 PostgreSQL services (`application.yml`) | Named pools (`<service>-hikari`), `maximum-pool-size` (`25` on `order-service`, `20` on `identity`/`catalog`/`cart`/`payment`/`inventory`, `15` on `notification`), `minimum-idle: 5` (`3` on `notification`), `connection-timeout: 3000ms`, `idle-timeout: 300000ms`, `max-lifetime: 1200000ms`, `leak-detection-threshold: 10000ms`. |
| **Hot-Path Flyway Database Indexes** | New Flyway migrations applied and verified against PostgreSQL 16 | `identity-service` `V3`: `idx_refresh_tokens_expires_active` (partial), `idx_addresses_user_default`; `catalog-service` `V4`: `idx_products_active_seller_created`, `idx_products_active_brand`, `idx_products_slug_lower`; `order-service` `V4`: `idx_orders_correlation_id` (partial), `idx_seller_sub_orders_seller_status_created`; `notification-service` `V3`: `idx_notifications_status_created`. |
| **Distributed Tracing & Observability** | `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp` across all 8 services | MDC level pattern `%5p [${spring.application.name:},%X{traceId:-},%X{spanId:-},%X{correlationId:-}]`, Actuator exposes `health,info,prometheus,metrics` (plus `circuitbreakers,retries` on `order-service` & `cart-service`), Prometheus `alerts.yml` (6 rules), provisioned Grafana datasources + 2 dashboards (`commerceadda-overview`, `commerceadda-resilience-kafka`), optional `otel-collector` profile in [docker-compose.yml](../infrastructure/docker-compose.yml). |

---

## 2. Verification Matrix Across All 8 Failure Scenarios

| # | Failure Scenario | Automated Verification Proof |
| :-: | :--- | :--- |
| **1** | **Outbox Crash Recovery / No Dual-Write Loss** | `OrderKafkaIntegrationTest#outboxRelayPublishesWithOrderIdKeyAndConsumerDeduplicatesAndRoutesPoisonPillToDlq`, `InventoryKafkaIntegrationTest`, `PaymentKafkaIntegrationTest` (`FOR UPDATE SKIP LOCKED` relay). |
| **2** | **Duplicate Kafka Event Idempotency** | `OrderKafkaIntegrationTest`, `InventoryKafkaIntegrationTest`, `PaymentKafkaIntegrationTest`, `NotificationKafkaIntegrationTest`, `CartKafkaIntegrationTest` (`processed_events` deduplication). |
| **3** | **Idempotent Checkout (`Idempotency-Key` double-click)** | `OrderIntegrationTest#checkoutFromCartSplitsMultiSellerSubOrdersEnforcesIdempotencyAndSellerFulfillment` & frontend `CustomerFlows.test.tsx`. |
| **4** | **Concurrent Last-Item Oversell Protection** | `InventoryIntegrationTest#concurrentReservationsPreventOversellUnderRealPostgreSqlContention` (PostgreSQL conditional SQL + optimistic lock under contention). |
| **5** | **Payment Gateway Timeout (`UNKNOWN` -> Reconciliation)** | `OrderIntegrationTest#paymentFailureCompensatesInventoryAndUnknownTimeoutRecoversSafely`, `PaymentIntegrationTest#unknownPaymentReconcilesViaSchedulerAndAdminAndHandlesSignedWebhooksWithReplayProtection`, `OrderClientResilienceTest#opensCircuitBreakerAfterRepeatedPayment5xxAndDegradesSafelyToUnknown`. |
| **6** | **Abandoned Reservation Expiry Cleanup** | `InventoryIntegrationTest#reservationRbacIdempotencyConfirmReleaseAndExpiryWorkEndToEnd`. |
| **7** | **Poison-Pill Kafka Event -> Retry & Dead-Letter Topic (`*.dlq`)** | Verified across `OrderKafkaIntegrationTest`, `CartKafkaIntegrationTest`, `InventoryKafkaIntegrationTest`, `PaymentKafkaIntegrationTest`, `NotificationKafkaIntegrationTest`. |
| **8** | **Notification Failure Isolation & Circuit Breaker Fail-Fast** | `NotificationKafkaIntegrationTest#consumesEventsIdempotentlyIsolatesEmailFailuresAndRoutesPoisonPillsToDlq`, `CartClientResilienceTest#opensInventoryCircuitBreakerAndFailsFastWith503`, `OrderClientResilienceTest#opensCatalogCircuitBreakerAndThrows503FastFailWhenOpen`. |

---

## 3. Observed Test Execution Summary (Track 12)

### A. Backend Microservices (`mvn test` with Docker Desktop `29.7.2` Testcontainers: PostgreSQL 16, Kafka, Redis 7)

| Module | Passed | Failures | Skipped | Key Reliability Suites Verified |
| :--- | :---: | :---: | :---: | :--- |
| `api-gateway` | 8 | 0 | 0 | `ApiGatewayIntegrationTest` (Redis rate limit `429`), `RateLimiterConfigTest` |
| `identity-service` | 16 | 0 | 0 | `IdentityIntegrationTest` (refresh token reuse detection, Flyway `V3`) |
| `catalog-service` | 10 | 0 | 0 | `CatalogIntegrationTest` (`V4` indexes), `CatalogRedisCacheIntegrationTest` (live Redis 7 cache & eviction) |
| `cart-service` | 11 | 0 | 0 | `CartIntegrationTest`, `CartKafkaIntegrationTest`, `CartClientResilienceTest` |
| `inventory-service` | 11 | 0 | 0 | `InventoryIntegrationTest`, `InventoryKafkaIntegrationTest` |
| `order-service` | 13 | 0 | 0 | `OrderIntegrationTest`, `OrderKafkaIntegrationTest`, `OrderClientResilienceTest` |
| `payment-service` | 9 | 0 | 0 | `PaymentIntegrationTest`, `PaymentKafkaIntegrationTest`, `HmacSignatureVerifierTest` |
| `notification-service` | 3 | 0 | 0 | `NotificationIntegrationTest` (`V3` index), `NotificationKafkaIntegrationTest` |
| **Total Backend** | **81** | **0** | **0** | All 8 microservice suites passed after final backend changes. |

### B. Frontend Unit, Build & Playwright E2E (`frontend/`)

- `pnpm --dir frontend lint` (`eslint .`): **Passed (0 errors)**
- `pnpm --dir frontend test` (`vitest run`): **4 test files / 9 tests passed** (`App.test.tsx`, `ProductDiscovery.test.tsx`, `CustomerFlows.test.tsx`, `PortalDashboards.test.tsx`)
- `pnpm --dir frontend build` (`tsc -b && vite build`): **Passed** with vendor manual chunking (`react-vendor`, `ui-vendor`, `data-vendor`, `index`)
- `pnpm --dir frontend test:e2e` (`playwright test`, Chromium): **3/3 E2E tests passed in 6.7s** against Vite dev server (`frontend/e2e/storefront.spec.ts`: Light default + Dark mode + announcement dismiss + `naturalWidth > 0` images; `/products` sort + List view + Detail specs + `/cart` auth redirect; `375px` mobile zero horizontal overflow + drawer navigation; catalog APIs fell back cleanly to dev seed preview because backend services on `:8080` were not booted simultaneously).

### C. `k6` Load & Stress Scripts (`scripts/load/`)

- Checked in [storefront-browse.js](../scripts/load/storefront-browse.js), [checkout-spike.js](../scripts/load/checkout-spike.js), and [gateway-rate-limit.js](../scripts/load/gateway-rate-limit.js).
- Validated syntax cleanly via `docker run --rm -v "${PWD}\scripts\load:/scripts:ro" grafana/k6 inspect <script>` for all three scripts.
- **Scope Note:** Live `k6` RPS/latency throughput benchmarks against an active multi-container runtime (`api-gateway` + 7 Spring Boot JVMs + Postgres/Redis/Kafka) were **not** executed during this offline/module verification track; see [scripts/load/README.md](../scripts/load/README.md) to run benchmarks against a running cluster.
