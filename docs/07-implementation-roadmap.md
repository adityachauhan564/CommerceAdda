# 07 — Prioritized Implementation Roadmap

The roadmap below maps directly to the **Conductor Master Plan** (`conductor/master-plan.md`):

| Priority | Track | Phase | Focus | Key Engineering Concepts Unlocked |
| :-: | :--- | :--- | :--- | :--- |
| **P0** | **Track 1** | Phase 1 | Architecture & Requirements (`/docs/`) | Domain boundaries, C4, Saga design, ADRs |
| **P0** | **Track 2** | Phase 2 | UI/UX Design System & Route Docs | Design tokens, WCAG contrast, multi-portal UX |
| **P0** | **Track 3** | Phase 3 | Monorepo, Service Skeletons & Docker Infra | Multi-module Maven, KRaft Kafka, Postgres, Redis, CI |
| **P1** | **Track 4** | Phase 4 | Identity Service & API Gateway | JWT, hashed refresh rotation, RBAC, IDOR, Rate Limiting |
| **P1** | **Track 5** | Phase 5 | Catalog Service | Seller ownership, JPA specs, Flyway, DB indexing |
| **P1** | **Track 6** | Phase 6 | Cart & Inventory Services | Conditional SQL, locking, reservation expiry, concurrency |
| **P1** | **Track 7** | Phase 7 | Order Service & Saga Orchestrator | State machine, snapshots, `UNKNOWN` timeout, compensation |
| **P1** | **Track 8** | Phase 8 | Payment Service | Simulated provider, webhooks, signature verification |
| **P1** | **Track 9** | Phase 9 | Kafka Event-Driven Architecture | Transactional Outbox, `orderId` key, DLQ, Testcontainers |
| **P2** | **Track 10** | Phase 10 | Notification Service | Independent consumer, idempotency, fault isolation |
| **P2** | **Track 11** | Phase 11 | CommerceAdda React Frontend | Customer, Seller & Admin portals wired to live APIs |
| **P2** | **Track 12** | Phase 12 | Reliability & Production Readiness | Resilience4j, OTel, Prometheus, Grafana, k6, Chaos |
| **P3** | **Track 13** | Phase 13 | AWS Deployment Preparation | ECS Fargate, RDS, MSK, ElastiCache, OIDC, Terraform |
| **P3** | **Track 14** | Review | Principal Engineer Review | End-to-end architecture audit & interview readiness |
