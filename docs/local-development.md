# CommerceAdda — Local Development & Startup Guide

## 1. Prerequisites
- **Java 21** (LTS) & **Apache Maven 3.9+**
- **Node.js 22+** & **pnpm 10+**
- **Docker & Docker Compose**

## 2. Environment Setup
Copy `.env.example` to `.env` (never commit `.env`):
```bash
cp .env.example .env
```

## 3. Start Local Infrastructure
Starts PostgreSQL 16 (7 isolated databases), Redis 7, Kafka (KRaft), Prometheus, and Grafana:
```bash
docker compose -f infrastructure/docker-compose.yml --env-file .env up -d
```
Validate Compose syntax:
```bash
docker compose -f infrastructure/docker-compose.yml config
```

## 4. Build & Test Backend Modules Independently
Each module in `contracts/` and `services/` is independently buildable:
```bash
# Contracts
cd contracts/common-events && mvn test

# Any microservice (example: api-gateway, identity-service, ...)
cd services/api-gateway && mvn test
cd services/identity-service && mvn test
```
Run a service locally with the `local` profile:
```bash
cd services/identity-service
mvn spring-boot:run -Dspring-boot.run.profiles=local
```
Health & OpenAPI endpoints (example ports `8080`–`8087`):
- `GET http://localhost:8081/api/v1/health`
- `GET http://localhost:8081/actuator/health`
- `GET http://localhost:8081/v3/api-docs`

## 5. Run & Verify Frontend (`frontend/`)
```bash
pnpm install
pnpm lint:web
pnpm test:web
pnpm build:web
pnpm dev:web
```

## 6. Verified Track 3 Build & Test Results

| Module / Check | Command | Result |
| :--- | :--- | :--- |
| `infrastructure/docker-compose.yml` | `docker compose -f infrastructure/docker-compose.yml config -q` | Passed (`exit 0`) |
| `contracts/common-events` | `mvn -B clean test` | Passed (2 tests, 0 failures) |
| `services/api-gateway` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/identity-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/catalog-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/cart-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/inventory-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/order-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/payment-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `services/notification-service` | `mvn -B clean test` | Passed (1 test, 0 failures) |
| `frontend/` | `pnpm lint:web`, `pnpm test:web`, `pnpm build:web` | Passed (ESLint 0 errors, Vitest 1/1, Vite build `dist/` OK) |
