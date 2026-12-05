# CommerceAdda Master Execution Plan

> **Mandatory Track Transition Gate:** Proceed to the next track **only after** the current track's PR passes GitHub Actions CI cleanly, is merged into `main` without any issues, and `main`'s post-merge CI check is verified green.

- [x] **Track 1 (Phase 1):** Conductor governance setup & complete technical architecture documentation under `docs/` (PRD, FR/NFR, RBAC, C4/Microservices diagrams, bounded contexts, DB ownership, Sync/Async matrix, Saga & failure recovery, Kafka catalog, API/Security/Deployment, ADRs, roadmap).
- [x] **Track 2 (Phase 2):** UI/UX Design System (`conductor/design-tokens.md`, `docs/design-system.md`, `docs/routes-and-pages.md`) for Customer, Seller, and Admin portals.
- [x] **Track 3 (Phase 3):** Monorepo & Infrastructure Bootstrap (`frontend/`, `services/`, `contracts/`, `infrastructure/`, `scripts/`, `.github/workflows/`, Docker Compose with PostgreSQL 16, Kafka KRaft, Redis 7, Prometheus, Grafana, `.env.example`, CI).
- [x] **Track 4 (Phase 4):** Identity Service (`identity-service`) & API Gateway (`api-gateway`) with `CUSTOMER`/`SELLER`/`ADMIN`/`OPERATIONS` roles, seller onboarding, addresses, hashed refresh token rotation/revocation, IDOR protection, rate limiting, correlation IDs, and RFC 7807 errors.
- [x] **Track 5 (Phase 5):** Catalog Service (`catalog-service`) with multi-seller products, categories, images, attributes, seller ownership checks, pagination/sorting/filtering/search, Flyway + seed data, and OpenAPI.
- [x] **Track 6 (Phase 6):** Cart Service (`cart-service`) & Inventory Service (`inventory-service`) with negative-stock prevention, optimistic/pessimistic & conditional SQL updates, idempotent reservations, reservation expiry, stock movements, and multi-customer concurrency tests.
- [x] **Track 7 (Phase 7):** Order Service (`order-service`) & Orchestrated Saga (snapshots, pricing, Parent Order + Seller Sub-Orders, state machine, `UNKNOWN` payment timeout handling, compensation, and recovery).
- [x] **Track 8 (Phase 8):** Payment Service (`payment-service`) with state machine (`CREATED`, `PROCESSING`, `SUCCEEDED`, `FAILED`, `UNKNOWN`, `REFUNDED`), idempotency keys, webhook signature verification, simulated provider, and reconciliation.
- [x] **Track 9 (Phase 9):** Kafka Event-Driven Architecture (`contracts/common-events` versioned schemas, Transactional Outbox, `orderId` partition key, idempotent consumers, retries, DLQ, consumer lag monitoring, Testcontainers crash-recovery tests).
- [ ] **Track 10 (Phase 10):** Notification Service (`notification-service`) independent Kafka consumer, in-app + email adapter, preferences, history, idempotency, DLQ, decoupled from order cancellation.
- [ ] **Track 11 (Phase 11):** CommerceAdda React Frontend (`frontend/` with React, TypeScript, Vite, Tailwind, shadcn/ui, React Router, TanStack Query, Axios, RHF, Zod) for Customer, Seller, and Admin portals wired to real APIs.
- [ ] **Track 12 (Phase 12):** Reliability & Production Readiness (Resilience4j, rate limiting, Redis cache invalidation, DB indexes, HikariCP, OpenTelemetry, Prometheus, Grafana, Playwright, k6, 8 failure scenario tests, factual report).
- [ ] **Track 13 (Phase 13):** AWS Deployment Preparation (production Dockerfiles, GitHub Actions + AWS OIDC, Terraform/IaC for ECS Fargate, ALB, ECR, RDS, ElastiCache, MSK/Kafka, S3, CloudWatch, Secrets Manager, Route 53, ACM, runbooks, cost drivers).
- [ ] **Track 14 (Review):** Principal Engineer Architecture & Quality Review (10-point audit + 10 technical interview questions).
