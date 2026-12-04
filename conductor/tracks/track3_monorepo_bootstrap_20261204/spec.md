# Track 3 Specification: Phase 3 — Initialize CommerceAdda Monorepo

Set up the **CommerceAdda** repository:
- `frontend/` (React, TypeScript, Vite, Tailwind CSS, `shadcn/ui`, React Router, TanStack Query)
- `services/` (8 independently buildable Java 21 / Spring Boot 3.4.x services: `api-gateway`, `identity-service`, `catalog-service`, `inventory-service`, `cart-service`, `order-service`, `payment-service`, `notification-service`)
- `contracts/` (`common-events` Maven library + `openapi/` docs)
- `infrastructure/` (`docker-compose.yml` with PostgreSQL 16, Kafka KRaft, Redis 7, Prometheus, Grafana)
- `docs/` (`local-development.md` + build/test results)
- `scripts/` (`init-databases.sql`)
- `.github/workflows/` (`ci.yml`)
- `.env.example` (no committed credentials)
