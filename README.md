# CommerceAdda

**CommerceAdda** is a full-stack **multi-vendor e-commerce marketplace** built with **Java 21, Spring Boot 3.4, Spring Cloud Gateway, React 19, TypeScript, Vite, PostgreSQL 16 (Flyway), Apache Kafka (KRaft), Redis 7, Resilience4j, OpenTelemetry, Prometheus, Grafana, Playwright, k6, and AWS Terraform**.

One customer cart can contain items from **different independent sellers**. CommerceAdda automatically splits that checkout into a **Parent Order** + **Seller Sub-Orders**, locks stock safely so two people can never buy the same last item, handles uncertain payment timeouts without guessing, and keeps emails/notifications completely decoupled via Kafka.

---

## Tech Stack at a Glance

| Layer | Technologies |
| :--- | :--- |
| **Backend Services (8)** | Java 21, Spring Boot `3.4.3`, Spring Cloud Gateway `2024.0.0`, Spring Security (JWT + RBAC), Flyway Migrations, SpringDoc OpenAPI |
| **Databases & Messaging** | PostgreSQL 16 (7 isolated databases + HikariCP), Redis 7 (Rate Limiting & Catalog Caching), Apache Kafka 3.9 (`KRaft` mode) |
| **Resilience & Observability** | Resilience4j (`CircuitBreaker` + `Retry`), Transactional Outbox (`FOR UPDATE SKIP LOCKED`), OpenTelemetry (`traceId`/`spanId`), Prometheus Alerts, Grafana Dashboards |
| **Frontend (`frontend/`)** | React 19, TypeScript, Vite (`pnpm`), Tailwind CSS, React Router, TanStack Query, Axios, React Hook Form + Zod |
| **Testing & Load** | JUnit 5 + Testcontainers (`postgres`, `kafka`, `redis`), Vitest + React Testing Library, Playwright (Chromium E2E), Grafana `k6` scripts |
| **Cloud & Deployment** | Multi-stage non-root Dockerfiles, Terraform (`VPC`, `ECS Fargate`, `ALB`, `ECR`, `RDS`, `ElastiCache`, `MSK`, `S3`, `CloudFront`, `Route 53`, `ACM`), GitHub Actions (`OIDC`) |

---

## 1. High-Level System Architecture

```mermaid
flowchart TB
    User["Customer / Seller / Admin Browser"] -->|"HTTPS"| Web["frontend/<br/>React 19 + TypeScript + Vite"]
    Web -->|"/api/v1/** + HttpOnly Cookie"| GW["api-gateway (:8080)<br/>JWT Auth + Header Stripping"]

    GW -->|"Token Bucket Rate Limit"| Redis[("Redis 7 (:6379)<br/>Rate Limits & Catalog Cache")]

    GW --> ID["identity-service (:8081)<br/>Auth, RBAC, Sellers, Addresses"]
    GW --> CAT["catalog-service (:8082)<br/>Products, Categories, Search"]
    GW --> CART["cart-service (:8083)<br/>Multi-Seller Cart"]
    GW --> INV["inventory-service (:8084)<br/>Atomic Stock & Reservations"]
    GW --> ORD["order-service (:8085)<br/>Saga Orchestrator & Sub-Orders"]
    GW --> PAY["payment-service (:8086)<br/>Payments, Webhooks, Reconciliation"]
    GW --> NOTIF["notification-service (:8087)<br/>In-App & Email Alerts"]

    CAT -->|"Read Cache + Evict on Write"| Redis
    CART -.->|"Resilient REST (Retry + CB)"| CAT
    CART -.->|"Resilient REST (Retry + CB)"| INV
    ORD -.->|"Resilient REST (CB / Reads Retry)"| CAT
    ORD -.->|"Reserve / Confirm / Release"| INV
    ORD -.->|"Process & Reconcile"| PAY

    ID --> DB_ID[("identity_db")]
    CAT --> DB_CAT[("catalog_db")]
    CART --> DB_CART[("cart_db")]
    INV --> DB_INV[("inventory_db")]
    ORD --> DB_ORD[("order_db")]
    PAY --> DB_PAY[("payment_db")]
    NOTIF --> DB_NOTIF[("notification_db")]

    ORD <-->|"Outbox + Events"| Kafka(("Apache Kafka (:9092)<br/>KRaft + *.dlq Topics"))
    INV <-->|"Outbox + Events"| Kafka
    PAY <-->|"Outbox + Events"| Kafka
    Kafka -->|"order.confirmed"| CART
    Kafka -->|"Order & Payment Events"| NOTIF

    Prom["Prometheus (:9090)<br/>& Alerts"] --> Graf["Grafana (:3001)<br/>Overview & Resilience Dashboards"]
```

---

## 2. How Checkout & Failure Recovery Work (Saga Flow)

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant GW as api-gateway
    participant Ord as order-service (Saga)
    participant Inv as inventory-service
    participant Pay as payment-service
    participant Kafka as Kafka + Outbox
    participant Notif as notification-service

    Customer->>GW: POST /api/v1/orders (Idempotency-Key)
    GW->>Ord: Verified JWT + X-User-Id + X-Correlation-Id
    Ord->>Ord: Save Order(PENDING) + SellerSubOrders + Outbox

    Ord->>Inv: Reserve Stock (sorted SKUs + atomic SQL)
    Inv-->>Ord: RESERVED (expires_at = 15m)
    Ord->>Ord: Update Status -> PAYMENT_PENDING

    Ord->>Pay: Process Payment (Idempotency-Key = orderId)
    alt Payment Succeeded
        Pay-->>Ord: SUCCEEDED
        Ord->>Inv: Confirm Reservation
        Ord->>Ord: Save Order(CONFIRMED) + Outbox(order.confirmed)
        Ord-->>Customer: 201 / 202 Order Confirmed
        Kafka->>Notif: Send confirmation email & bell alert
    else Payment Declined
        Pay-->>Ord: FAILED
        Ord->>Inv: Release Reserved Stock
        Ord->>Ord: Save Order(CANCELLED) + Outbox(order.cancelled)
        Kafka->>Notif: Send cancellation notification
    else Gateway Timeout / 5xx / Circuit Open
        Pay-->>Ord: UNKNOWN
        Ord->>Ord: Save Order(PAYMENT_UNKNOWN)
        Note over Ord,Pay: Background schedulers verify final status<br/>before either Confirming or Releasing stock
    end
```

---

## 3. Microservices, Ports & Databases

| Module / Service | Port | Responsibility | Owned Storage |
| :--- | :---: | :--- | :--- |
| [api-gateway](./services/api-gateway) | `8080` | JWT check, strips spoofed `X-User-*` headers, Redis rate limit (`429`), OpenAPI routing | Redis 7 |
| [identity-service](./services/identity-service) | `8081` | Registration, login, SHA-256 refresh rotation & reuse theft detection, seller onboarding, addresses | `identity_db` |
| [catalog-service](./services/catalog-service) | `8082` | Categories, seller products, search/filter/sort specs, Redis slug & category caching | `catalog_db` + Redis |
| [cart-service](./services/cart-service) | `8083` | Customer cart enrichment, seller grouping, clears cart async on `commerceadda.order.confirmed` | `cart_db` |
| [inventory-service](./services/inventory-service) | `8084` | Stock balances, concurrency-safe atomic reservations, `15m` expiry cleanup, movement ledger | `inventory_db` |
| [order-service](./services/order-service) | `8085` | Checkout snapshots, Parent Order + Seller Sub-Orders, idempotency keys, Saga & recovery | `order_db` |
| [payment-service](./services/payment-service) | `8086` | Simulated charge provider, HMAC webhook verification, `UNKNOWN` reconciliation scheduler, refunds | `payment_db` |
| [notification-service](./services/notification-service) | `8087` | Independent Kafka consumer for in-app alerts & email delivery (isolated from checkout) | `notification_db` |
| [common-events](./contracts/common-events) | — | Versioned `EventEnvelope`, `KafkaTopics` constants, and `MarketplaceEvents` payloads | Library JAR |
| [frontend](./frontend) | `5173` | Storefront, Catalog Discovery, Multi-Vendor Cart/Checkout, Seller Portal & Admin Console | Browser / Nginx |

---

## 4. Multi-Portal Frontend (`frontend/`)

Built cleanly with centralized Light (`#4F46E5` / `#F8FAFC`) and Dark (`#0B1220` / `#818CF8`) CSS variables ([index.css](./frontend/src/index.css)), WCAG-friendly keyboard skip links, reduced-motion support, and honest empty states (never faking product ratings, discounts, or seller badges when absent from APIs).

| Experience | Routes | Role Access |
| :--- | :--- | :--- |
| **Storefront & Discovery** | `/`, `/products`, `/products/:slug`, `/login`, `/register` | Public |
| **Customer Account** | `/cart`, `/checkout`, `/orders`, `/orders/:id/tracking`, `/addresses`, `/profile`, `/notifications` | `CUSTOMER` / Authenticated |
| **Seller Dashboard** | `/seller/dashboard`, `/seller/products`, `/seller/inventory`, `/seller/orders`, `/seller/analytics` | `SELLER` |
| **Admin & Ops Console** | `/admin/dashboard`, `/admin/users`, `/admin/sellers`, `/admin/products`, `/admin/orders`, `/admin/payments`, `/admin/monitoring` | `ADMIN` / `OPERATIONS` |

---

## 5. Quick Start (Run Locally)

### Prerequisites
- **Java 21**, **Maven 3.9+**, **Node.js 22+**, **pnpm 10+**, and **Docker Desktop / Docker Engine**

### 1. Copy Environment Config & Start Infrastructure
Starts PostgreSQL 16 (initialized with all 7 DBs via [init-databases.sql](./scripts/init-databases.sql)), Redis 7, Kafka KRaft, Prometheus, and Grafana:
```bash
cp .env.example .env
docker compose -f infrastructure/docker-compose.yml --env-file .env up -d
```

### 2. Run Backend Microservices & Tests
```bash
# Install shared Kafka event contracts locally
mvn -B -f contracts/common-events/pom.xml test install

# Run full unit + Testcontainers tests for any service (example: order-service)
mvn -B -f services/order-service/pom.xml test

# Run a service locally
cd services/identity-service && mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### 3. Run & Test Frontend
```bash
pnpm install
pnpm lint:web
pnpm test:web
pnpm build:web
pnpm --dir frontend test:e2e   # Chromium Playwright E2E suite
pnpm dev:web                   # Opens http://localhost:5173
```

### 4. Validate Observability, Load Scripts & AWS Terraform
```bash
# Validate Prometheus & Grafana Compose setup
docker compose -f infrastructure/docker-compose.yml config -q

# Inspect k6 load & stress scripts via Docker
docker run --rm -v "${PWD}/scripts/load:/scripts:ro" grafana/k6 inspect /scripts/storefront-browse.js

# Validate AWS Terraform syntax cleanly via Docker (does NOT provision cloud resources)
docker run --rm -v "${PWD}/infrastructure/terraform:/work" -w /work hashicorp/terraform:1.10 init -backend=false
docker run --rm -v "${PWD}/infrastructure/terraform:/work" -w /work hashicorp/terraform:1.10 validate
```

---

## 6. System Design Q&A (In Simple Words)

Plain, everyday answers explaining how all parts of CommerceAdda fit together cleanly.

<details>
<summary><strong>1. Why did we build 8 small services instead of 1 big backend app?</strong></summary>

Because different parts of an online store change and grow differently:
- Thousands of people browse products (`catalog-service`), while far fewer people actually hit checkout (`order-service`, `payment-service`).
- With separate services, we can scale or cache `catalog-service` heavily without touching payments or stock locking.
- If the email sender (`notification-service`) crashes, customers can still browse, pay, and place orders without any downtime.

</details>

<details>
<summary><strong>2. What happens when one customer buys items from two different sellers in the same cart?</strong></summary>

Imagine buying shoes from **Seller A** and a bag from **Seller B** in one checkout:
- `order-service` creates **1 Parent Order** (`OrderEntity`) for the customer's payment and receipt.
- Inside that order, it creates **2 Seller Sub-Orders** (`SellerSubOrderEntity`)—one for Seller A and one for Seller B.
- That way the customer pays once, while Seller A only sees and ships the shoes (`SellerOrdersPage`) and Seller B only sees and ships the bag. Each seller has their own tracking and delivery status!

</details>

<details>
<summary><strong>3. What if the Payment Gateway hangs or times out right after the customer tries to pay?</strong></summary>

When a payment call times out (`504` / socket timeout), **we do not know** if the bank took the money or not!
- If we blindly say *"Payment Failed"* and cancel the order, the customer might actually get charged with no order.
- If we blindly retry charging, the customer might get charged **twice**.
- **CommerceAdda's fix:** We mark the payment as `UNKNOWN` and the order as `PAYMENT_UNKNOWN`, keep the stock reserved safely, and let our background job (`PaymentReconciliationScheduler` + `SagaRecoveryScheduler`) ask the payment provider for the real final answer before either confirming or cancelling.

</details>

<details>
<summary><strong>4. What if our server saves an order in PostgreSQL and crashes right before telling Kafka?</strong></summary>

If you write to PostgreSQL and then try to send a Kafka message separately, a server crash in between means your order is saved in the database, **but Kafka never hears about it** (data stays stuck forever).
- **CommerceAdda's fix (Transactional Outbox):** In the exact same database transaction where we save the Order, we also insert a row into an `outbox_events` table.
- Either both save together, or neither saves!
- A background relay worker ([OutboxRelayService.java](./services/order-service/src/main/java/com/commerceadda/order/kafka/OutboxRelayService.java)) reliably picks up pending rows and pushes them to Kafka even after a crash.

</details>

<details>
<summary><strong>5. Why does `order-service` coordinate checkout steps instead of letting services just chain Kafka messages blindly?</strong></summary>

When money and inventory are involved, debugging *"where did my order get stuck?"* across 5 random services is very painful.
- Having `order-service` act as the **conductor (Orchestrated Saga)** keeps the entire checkout state machine in one place (`SagaInstanceEntity`: `PENDING` -> `INVENTORY_RESERVED` -> `PAYMENT_PENDING` -> `CONFIRMED` / `COMPENSATING` -> `CANCELLED`).
- Meanwhile, non-critical side tasks like clearing the cart (`cart-service`) and sending emails (`notification-service`) simply listen to final Kafka events asynchronously.

</details>

<details>
<summary><strong>6. If the email/notification server goes down, does checkout break or roll back a customer's paid order?</strong></summary>

**No, never!**
- `notification-service` runs completely separately and listens only to finished Kafka events (`commerceadda.order.confirmed`, `commerceadda.order.cancelled`, `commerceadda.payment.failed`).
- It does not emit events back to `order-service`. If SMTP fails, `notification-service` retries locally and stores failed deliveries in its own DB/DLQ (`NotificationKafkaIntegrationTest`) without ever slowing down or cancelling a customer's purchase.

</details>

<details>
<summary><strong>7. How does Redis make product browsing fast without showing old prices when a seller updates a product?</strong></summary>

We use **Cache-Aside + Evict on Write** in `catalog-service` ([CatalogCacheConfig.java](./services/catalog-service/src/main/java/com/commerceadda/catalog/config/CatalogCacheConfig.java)):
- When shoppers load categories or open `/products/slug/...`, `catalog-service` saves the result in Redis for 5 minutes (`@Cacheable`) so repeated page loads skip PostgreSQL completely.
- As soon as a seller edits a product price/title or an admin toggles status (`@CacheEvict`), Spring immediately deletes that cached entry from Redis so the very next shopper reads fresh data from PostgreSQL.

</details>

<details>
<summary><strong>8. How do we stop bots or traffic spikes from crashing login or checkout endpoints?</strong></summary>

At the front door (`api-gateway`), [RedisRateLimitGatewayFilterFactory.java](./services/api-gateway/src/main/java/com/commerceadda/gateway/filter/RedisRateLimitGatewayFilterFactory.java) runs a **Token Bucket limiter** in Redis:
- Sensitive routes like `/api/v1/auth/**` have tight limits (`5 req/sec`, `10` burst), while browsing routes allow higher bursts (`60 req/sec`, `120` burst).
- Once a user or IP runs out of tokens, the Gateway rejects requests right at the edge with a clean `429 Too Many Requests` JSON error so backend databases stay protected.
- If Redis itself temporarily goes down, the filter **fails open** with a warning log instead of locking everyone out of the site.

</details>

<details>
<summary><strong>9. What if Kafka delivers the same message twice, or delivers corrupted JSON?</strong></summary>

Kafka guarantees *"at-least-once"* delivery, meaning duplicate messages can happen during network hiccups:
- Every consumer keeps a `processed_events` table storing `event_id` as a primary key inside the exact same DB transaction as its work. If the same `event_id` arrives twice, it is ignored safely!
- If a message has broken JSON or fails after 3 short retries, our Kafka consumer config sends it to a **Dead-Letter Topic (`*.dlq`)** so one bad message never blocks the whole queue.

</details>

<details>
<summary><strong>10. How does deployment to AWS avoid storing permanent AWS passwords inside GitHub?</strong></summary>

Instead of pasting long-lived `AWS_ACCESS_KEY_ID` / `SECRET_ACCESS_KEY` strings into GitHub Secrets:
- Terraform creates an **AWS OIDC Identity Provider** trusted strictly by this GitHub repository ([security_secrets_iam.tf](./infrastructure/terraform/security_secrets_iam.tf)).
- When [deploy-aws.yml](./.github/workflows/deploy-aws.yml) runs, GitHub asks AWS for a short-lived temporary token valid only for that job—pushing container images to ECR, syncing static React files to private S3 + CloudFront, and rolling ECS Fargate services safely.

</details>

---

## 7. Low-Level Design (LLD) Q&A (In Simple Words)

Plain answers explaining the exact tricks inside our Java classes, SQL tables, and React code.

<details>
<summary><strong>1. Two people click "Buy" on the last 1 headphone at the exact same millisecond. How do we stop overselling?</strong></summary>

Instead of reading stock in Java (`if (qty >= 1)`), modifying it, and saving later (which breaks under concurrency), [InventoryItemRepository.java](./services/inventory-service/src/main/java/com/commerceadda/inventory/repository/InventoryItemRepository.java) runs a single **atomic conditional SQL update**:
```sql
UPDATE inventory_items
   SET available_qty = available_qty - :qty,
       reserved_qty  = reserved_qty + :qty,
       version       = version + 1
 WHERE product_id = :productId
   AND available_qty >= :qty
```
PostgreSQL locks that single row during the `UPDATE`. Customer #1 updates `1` row and wins. Customer #2 immediately sees `0` available, updates `0` rows, and gets rejected—backed up by a DB `CHECK (available_qty >= 0)` rule so stock can **never** go negative!

</details>

<details>
<summary><strong>2. Two shoppers buy Item A and Item B at the same time—how do we avoid database deadlocks?</strong></summary>

If Shopper 1 locks **Item A then Item B**, while Shopper 2 locks **Item B then Item A**, both database transactions can freeze forever waiting on each other (deadlock!).
- In [InventoryReservationService.java](./services/inventory-service/src/main/java/com/commerceadda/inventory/service/InventoryReservationService.java), `aggregateAndSortByProduct(...)` sorts all product IDs into a **consistent alphabetical `TreeMap` order** before running any `UPDATE`.
- Because everyone always locks `A` before `B`, circular deadlocks cannot happen.

</details>

<details>
<summary><strong>3. What if a customer double-clicks "Place Order" or their Wi-Fi drops and retries?</strong></summary>

The frontend ([CheckoutPage.tsx](./frontend/src/pages/customer/CheckoutPage.tsx)) creates a unique `Idempotency-Key` UUID for each checkout attempt and keeps that same key if the user clicks retry.
- In [OrderService.java](./services/order-service/src/main/java/com/commerceadda/order/service/OrderService.java), `order_db.idempotency_keys` stores that key alongside a hash of the request payload and the saved response.
- If the exact same request arrives again, `order-service` simply returns the original order instead of creating a second order or charging again!

</details>

<details>
<summary><strong>4. Why do we keep HTTP calls OUTSIDE `@Transactional` database blocks in Java?</strong></summary>

Suppose `checkout()` had `@Transactional` around the whole method, and inside it called `paymentClient.processPayment()` over the network.
- Every thread waiting 3 seconds for a slow payment gateway holds a PostgreSQL connection hostage the entire time!
- Soon your HikariCP pool (`25` connections max) runs empty, and even simple `GET /orders` pages freeze.
- Instead, [OrderSagaOrchestrator.java](./services/order-service/src/main/java/com/commerceadda/order/service/OrderSagaOrchestrator.java) uses `TransactionTemplate` (`writeTx`) only for tiny, fast DB writes—keeping network calls strictly **outside** open DB transactions.

</details>

<details>
<summary><strong>5. On the frontend, why do multiple `401` errors share one single refresh request?</strong></summary>

When the homepage or dashboard loads, React might fire 3 API calls at the exact same moment. If your short-lived access token just expired:
- If all 3 failed calls tried to hit `POST /api/v1/auth/refresh` separately, call #1 would rotate the refresh token, and calls #2 & #3 would send the **now-revoked old token**—tricking the backend into thinking a hacker stole the session!
- Our Axios client ([apiClient.ts](./frontend/src/lib/apiClient.ts)) uses a **single-flight promise lock**: call #1 refreshes the token once, while calls #2 and #3 pause in a queue and automatically replay using the fresh token.

</details>

<details>
<summary><strong>6. How do we catch stolen Refresh Tokens without saving raw tokens in PostgreSQL?</strong></summary>

Think of refresh tokens like one-time movie tickets tracked by family:
- In [AuthService.java](./services/identity-service/src/main/java/com/commerceadda/identity/service/AuthService.java), we never save the raw cookie string in `identity_db`—only its **SHA-256 hash** plus a `token_family_id`.
- Every `/refresh` revokes the old token (`revoked_at`) and issues a new one in the same family.
- If someone later tries to reuse an already-revoked token hash, we know either the user or an attacker has a leaked copy, so we immediately revoke the **entire token family** (`@Transactional(noRollbackFor = ApiException.class)` commits the revocation before returning `401`)!

</details>

<details>
<summary><strong>7. What stops a hacker from faking `X-User-Id` or `X-User-Roles: ADMIN` headers?</strong></summary>

Downstream services trust `X-User-Id` and `X-User-Roles` headers sent by `api-gateway`. What if a client attaches `X-User-Roles: ADMIN` directly in Postman?
- Before inspecting anything else, [GatewayJwtAuthWebFilter.java](./services/api-gateway/src/main/java/com/commerceadda/gateway/filter/GatewayJwtAuthWebFilter.java) **deletes** all client-sent `X-User-Id`, `X-User-Roles`, `X-User-Email`, and `X-Seller-Id` headers on **every** incoming request (even unauthenticated ones!).
- Only after verifying the cryptographic JWT signature does the Gateway attach fresh trusted headers.

</details>

<details>
<summary><strong>8. If two copies of `order-service` run at once, won't both pick up and double-send the same Outbox row?</strong></summary>

No—because our SQL query in `OutboxEventRepository` uses PostgreSQL **`FOR UPDATE SKIP LOCKED`**:
- Server #1 locks Batch A (say rows `1..50`).
- When Server #2 polls a split second later, `SKIP LOCKED` tells PostgreSQL *"skip any rows already locked by someone else and give me rows `51..100`."*
- Both instances publish cleanly in parallel without blocking each other or sending duplicates.

</details>

<details>
<summary><strong>9. Why do our services retry failed catalog reads automatically, but NOT retry failed payment charges?</strong></summary>

In [ResilientClientExecutor.java](./services/order-service/src/main/java/com/commerceadda/order/client/ResilientClientExecutor.java):
- Reading product info (`CatalogClient`, `CartClient`, `IdentityClient`) is safe to repeat (`executeRead`: **3 automatic retries** on network timeouts/`5xx`, wrapped around a CircuitBreaker that ignores normal `404`/`4xx` errors).
- Charging money or reserving stock (`PaymentClient.processPayment`, `InventoryClient.reserveStock`) changes state, so we wrap them only in a **CircuitBreaker** (`executeCircuitBroken`) with **no blind client retries**. If downstream fails 50% of calls, the circuit opens (`CallNotPermittedException`) and fails fast to `UNKNOWN` / `UNAVAILABLE` cleanly!

</details>

<details>
<summary><strong>10. Why is `orderId` used as the Kafka partition key for order events?</strong></summary>

Kafka only guarantees strict message order **inside a single partition**, not across different partitions.
- By setting the Kafka message key to `orderId` in `OutboxRelayService`, every event for Order #123 (`order.created` -> `order.confirmed` or `order.cancelled`) always lands on the **same Kafka partition**.
- That ensures `notification-service` or `cart-service` never accidentally processes *"Order Cancelled"* before *"Order Created"*.

</details>

---

## 8. AWS Production Deployment Blueprint

Modular Terraform IaC in [infrastructure/terraform/](./infrastructure/terraform/versions.tf) prepares full AWS infrastructure (without auto-provisioning live resources):
- **Edge & Frontend:** Private **S3** bucket + **CloudFront** (Origin Access Control) routing `/api/*` directly to the **Application Load Balancer**, paired with **Route 53** + **ACM** TLS certificates (separate regional cert for ALB + `us-east-1` cert for CloudFront).
- **Compute & Service Discovery:** **Amazon ECR** repositories (`Max 10 images` lifecycle policy) + **ECS Fargate** services in private app subnets resolving each other via **AWS Cloud Map** (`commerceadda.local:8081–8087`), streaming structured trace logs to **CloudWatch**.
- **Stateful & Secrets Tier:** **RDS PostgreSQL 16**, **ElastiCache Redis 7**, **Amazon MSK (Kafka 3.6)** in private data subnets, with DB/JWT/Webhook credentials stored in **AWS Secrets Manager**.

---

## 9. Complete Documentation Map

| Guide | Topic |
| :--- | :--- |
| [docs/README.md](./docs/README.md) | Master Documentation Index |
| [docs/01-prd-and-requirements.md](./docs/01-prd-and-requirements.md) | PRD, Functional/Non-Functional Requirements & RBAC |
| [docs/02-architecture-diagrams.md](./docs/02-architecture-diagrams.md) | C4 System Context, Container & Microservice Diagrams |
| [docs/03-service-boundaries-and-data.md](./docs/03-service-boundaries-and-data.md) | Bounded Contexts, DB Ownership & Sync/Async Matrix |
| [docs/04-saga-events-and-resilience.md](./docs/04-saga-events-and-resilience.md) | Order/Payment State Machines, Saga & Failure Scenarios |
| [docs/05-api-security-and-deployment.md](./docs/05-api-security-and-deployment.md) | RFC 7807 APIs, JWT/HMAC Security & Deployment Overview |
| [docs/frontend-guide.md](./docs/frontend-guide.md) | React 19 UI/UX Architecture, Routes & Light/Dark Tokens |
| [docs/reliability-report.md](./docs/reliability-report.md) | Resilience4j, Caching, Flyway Indexes, 8-Scenario Tests & `k6` Report |
| [docs/aws-deployment.md](./docs/aws-deployment.md) | AWS Terraform Runbook, OIDC Rollouts, Rollbacks & Cost Drivers |
| [docs/principal-engineer-review.md](./docs/principal-engineer-review.md) | Principal Engineer 10-Point Code Audit & Deep Technical Interview Q&A |
| [conductor/master-plan.md](./conductor/master-plan.md) | Completed 14-Track Execution Registry |
