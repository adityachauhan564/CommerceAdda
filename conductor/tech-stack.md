# Technology Stack: CommerceAdda

## 1. Architecture Pattern
- **Event-Driven Microservices Monorepo:** 8 independently buildable services (`api-gateway`, `identity-service`, `catalog-service`, `inventory-service`, `cart-service`, `order-service`, `payment-service`, `notification-service`) + shared versioned event contracts (`contracts/common-events`) + React SPA (`frontend/`).
- **Database-per-Service:** Dedicated PostgreSQL 16 database per stateful service, managed exclusively via Flyway migrations. No cross-service database joins or shared tables.
- **Distributed Consistency:** Orchestrated Saga (`order-service`) + Transactional Outbox + Idempotent Kafka Consumers (`processed_events`) + Atomic Conditional SQL for inventory reservations.

## 2. Frontend (`frontend/`)
- **Framework:** React 18+ with TypeScript (strict mode) and Vite
- **Package Manager:** `pnpm`
- **Routing & State:** React Router, TanStack Query, Axios
- **Forms & Validation:** React Hook Form + Zod
- **Styling & UI:** Tailwind CSS, `shadcn/ui`, `lucide-react` icons, Light & Dark themes
- **Testing & Quality:** `vitest run`, React Testing Library, Playwright (E2E), ESLint, `tsc --noEmit`

## 3. Backend (`services/*` & `contracts/*`)
- **Language & Runtime:** Java 21 (LTS)
- **Framework:** Spring Boot 3.4.x & Spring Cloud (Gateway, Resilience4j)
- **Build Tool:** Apache Maven (`mvn test` independently per service)
- **Persistence:** PostgreSQL 16 + Spring Data JPA + Flyway
- **Security:** Spring Security, BCrypt, JWT access tokens, SHA-256 hashed refresh tokens with rotation & revocation
- **API Docs & Observability:** `springdoc-openapi`, Spring Boot Actuator, Micrometer, OpenTelemetry, Prometheus, Grafana
- **Testing:** JUnit 5, Mockito, MockMvc / WebTestClient, Testcontainers (PostgreSQL & Kafka)

## 4. Infrastructure & Messaging (`infrastructure/`)
- **Containerization:** Docker & Docker Compose
- **Messaging:** Apache Kafka (KRaft mode — no ZooKeeper) with JSON `EventEnvelope<T>` + `eventVersion`
- **Caching & Rate Limiting:** Redis 7
- **Cloud Target (Phase 13):** AWS (ALB, ECS Fargate, ECR, RDS PostgreSQL, ElastiCache Redis, MSK/Kafka, S3, CloudWatch, Secrets Manager, Route 53, ACM, GitHub Actions OIDC)
