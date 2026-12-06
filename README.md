<div id="top" align="center">

<img src="./docs/assets/commerceadda-banner.svg" alt="CommerceAdda — Multi-Vendor E-Commerce Marketplace" width="100%" />

<br/><br/>

<p>
  <a href="https://github.com/adityachauhan564/CommerceAdda/actions/workflows/ci.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/adityachauhan564/CommerceAdda/ci.yml?branch=main&style=for-the-badge&label=CI%20Build&logo=githubactions&logoColor=white" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.4.3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 3.4.3" />
  <img src="https://img.shields.io/badge/React-19-20232A?style=for-the-badge&logo=react&logoColor=61DAFB" alt="React 19" />
  <img src="https://img.shields.io/badge/TypeScript-5.7-3178C6?style=for-the-badge&logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/PostgreSQL-16-316192?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL 16" />
  <img src="https://img.shields.io/badge/Apache_Kafka-KRaft-231F20?style=for-the-badge&logo=apachekafka&logoColor=white" alt="Apache Kafka" />
  <img src="https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white" alt="Redis 7" />
  <img src="https://img.shields.io/badge/Resilience4j-Fault_Tolerant-0891B2?style=for-the-badge" alt="Resilience4j" />
  <img src="https://img.shields.io/badge/Playwright-E2E-2EAD33?style=for-the-badge&logo=playwright&logoColor=white" alt="Playwright E2E" />
  <img src="https://img.shields.io/badge/Terraform-AWS_ECS-7B42BC?style=for-the-badge&logo=terraform&logoColor=white" alt="Terraform AWS" />
</p>

<h3>
  <strong>Production-Grade Multi-Vendor E-Commerce Platform</strong><br/>
  <sub>8 Spring Boot Microservices · Orchestrated Saga &amp; Transactional Outbox · React 19 Marketplace · AWS IaC</sub>
</h3>

<p>
  <a href="#-live-ui-showcase">Live UI</a> &nbsp;·&nbsp;
  <a href="#-why-commerceadda-stands-out">Highlights</a> &nbsp;·&nbsp;
  <a href="#-system-architecture">Architecture</a> &nbsp;·&nbsp;
  <a href="#-microservices-catalog">Services</a> &nbsp;·&nbsp;
  <a href="#-quick-start">Quick Start</a> &nbsp;·&nbsp;
  <a href="#-system-design-qa-in-simple-words">System Design Q&amp;A</a> &nbsp;·&nbsp;
  <a href="#-low-level-design-lld-qa-in-simple-words">LLD Q&amp;A</a> &nbsp;·&nbsp;
  <a href="#-aws-cloud-blueprint">AWS</a>
</p>

</div>

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## ✨ Overview

**CommerceAdda** is a complete **multi-vendor e-commerce marketplace** where one shopper cart can mix items from **multiple independent sellers**. During checkout, CommerceAdda splits that cart into a **Parent Order** + per-seller **Seller Sub-Orders**, reserves inventory atomically so two people can never buy the same last item, handles uncertain payment gateway timeouts (`PAYMENT_UNKNOWN`) safely instead of guessing, and keeps emails/notifications cleanly isolated over Kafka.

> [!IMPORTANT]
> Every design claim, diagram, test badge, and Q&A answer in this README maps directly to verified source files in this repository—no fabricated numbers or mock metrics.

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## 🎨 Live UI Showcase

Built with React 19, TypeScript, Tailwind CSS, TanStack Query, and centralized Light (`#F8FAFC` / `#4F46E5`) & Dark (`#0B1220` / `#818CF8`) CSS variables ([index.css](./frontend/src/index.css)):

<table>
  <tr>
    <th width="50%">☀️ Light Theme (Default Storefront)</th>
    <th width="50%">🌙 Dark Theme (Instant Toggle + Persisted)</th>
  </tr>
  <tr>
    <td><img src="./docs/assets/storefront-light.png" alt="CommerceAdda Light Theme Storefront" width="100%" /></td>
    <td><img src="./docs/assets/storefront-dark.png" alt="CommerceAdda Dark Theme Storefront" width="100%" /></td>
  </tr>
</table>

| Experience / Portal | Key Routes | Role Guard |
| :--- | :--- | :--- |
| 🛍️ **Public Storefront & Discovery** | `/`, `/products`, `/products/:slug`, `/login`, `/register` | Public |
| 🧾 **Customer Shopping & Orders** | `/cart`, `/checkout`, `/orders`, `/orders/:id/tracking`, `/addresses`, `/profile`, `/notifications` | `CUSTOMER` / Authenticated |
| 🏪 **Seller Workbench** | `/seller/dashboard`, `/seller/products`, `/seller/inventory`, `/seller/orders`, `/seller/analytics` | `SELLER` |
| 🛡️ **Admin & Ops Console** | `/admin/dashboard`, `/admin/users`, `/admin/sellers`, `/admin/products`, `/admin/orders`, `/admin/payments`, `/admin/monitoring` | `ADMIN` / `OPERATIONS` |

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## 🚀 Why CommerceAdda Stands Out

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🛒 Multi-Seller Order Splitting</h3>
      One checkout splits automatically into a <strong>Parent Order</strong> + individual <strong>Seller Sub-Orders</strong> so each seller tracks, ships, and fulfills only their items independently.
    </td>
    <td width="50%" valign="top">
      <h3>🔒 Zero-Oversell Concurrency Locks</h3>
      Deterministic SKU sorting (<code>TreeMap</code>) prevents deadlocks while atomic conditional SQL (<code>available_qty &gt;= :qty</code>) + DB <code>CHECK</code> constraints stop double-selling cold.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>💳 Safe <code>PAYMENT_UNKNOWN</code> Reconciliation</h3>
      Gateway timeouts and open circuit breakers never blindly cancel or double-charge; orders hold in <code>PAYMENT_UNKNOWN</code> until background schedulers confirm reality.
    </td>
    <td width="50%" valign="top">
      <h3>📨 Transactional Outbox + Dead-Letter Queues</h3>
      PostgreSQL <code>FOR UPDATE SKIP LOCKED</code> outbox relays paired with <code>orderId</code> partitioning, <code>processed_events</code> deduplication, and <code>*.dlq</code> isolation prevent dual-write loss.
    </td>
  </tr>
</table>

> [!TIP]
> **Resilience Tuned Per Call Type:** Read calls (`CatalogClient`, `CartClient`, `IdentityClient`) use Resilience4j `Retry` (3 attempts) + `CircuitBreaker`, while state-changing calls (`PaymentClient.processPayment`, `InventoryClient.reserveStock`) skip blind retries and degrade cleanly to `UNKNOWN` / `UNAVAILABLE`.

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## 🏗️ System Architecture

```mermaid
flowchart TB
    classDef browser fill:#EEF2FF,stroke:#4F46E5,color:#1E1B4B,stroke-width:2px
    classDef gateway fill:#4F46E5,stroke:#312E81,color:#FFFFFF,stroke-width:2px
    classDef service fill:#ECFEFF,stroke:#0891B2,color:#0E4F5C,stroke-width:1.5px
    classDef saga fill:#FEF3C7,stroke:#D97706,color:#78350F,stroke-width:2px
    classDef db fill:#F0FDF4,stroke:#16A34A,color:#14532D,stroke-width:1.5px
    classDef redis fill:#FEE2E2,stroke:#DC2626,color:#7F1D1D,stroke-width:1.5px
    classDef kafka fill:#FFF7ED,stroke:#EA580C,color:#7C2D12,stroke-width:2px
    classDef obs fill:#F3E8FF,stroke:#7C3AED,color:#4C1D95,stroke-width:1.5px

    User["🌐 Customer / Seller / Admin Browser"] -->|"HTTPS"| Web["⚛️ frontend/ (:5173)<br/>React 19 + TypeScript + Vite"]
    Web -->|"/api/v1/** + HttpOnly Cookie"| GW["🚪 api-gateway (:8080)<br/>JWT Auth + Header Stripping"]

    GW -->|"Token Bucket Limit"| Redis[("⚡ Redis 7 (:6379)<br/>Rate Limits &amp; Catalog Cache")]

    GW --> ID["🪪 identity-service (:8081)<br/>Auth, RBAC, Sellers"]
    GW --> CAT["📦 catalog-service (:8082)<br/>Products, Categories, Search"]
    GW --> CART["🛒 cart-service (:8083)<br/>Multi-Seller Cart"]
    GW --> INV["📊 inventory-service (:8084)<br/>Atomic Stock &amp; Reservations"]
    GW --> ORD["🎯 order-service (:8085)<br/>Saga Orchestrator &amp; Sub-Orders"]
    GW --> PAY["💳 payment-service (:8086)<br/>Charges, Webhooks, Reconciliation"]
    GW --> NOTIF["🔔 notification-service (:8087)<br/>In-App &amp; Email Alerts"]

    CAT -->|"Cache + Evict"| Redis
    CART -.->|"Retry + CB"| CAT
    CART -.->|"Retry + CB"| INV
    ORD -.->|"Retry + CB"| CAT
    ORD -.->|"Reserve / Confirm"| INV
    ORD -.->|"Charge / Reconcile"| PAY

    ID --> DB_ID[("identity_db")]
    CAT --> DB_CAT[("catalog_db")]
    CART --> DB_CART[("cart_db")]
    INV --> DB_INV[("inventory_db")]
    ORD --> DB_ORD[("order_db")]
    PAY --> DB_PAY[("payment_db")]
    NOTIF --> DB_NOTIF[("notification_db")]

    ORD <-->|"Outbox + Events"| Kafka(("🪵 Apache Kafka (:9092)<br/>KRaft + *.dlq Topics"))
    INV <-->|"Outbox + Events"| Kafka
    PAY <-->|"Outbox + Events"| Kafka
    Kafka -->|"order.confirmed"| CART
    Kafka -->|"Order &amp; Payment Events"| NOTIF

    Prom["📈 Prometheus (:9090)<br/>&amp; Alert Rules"] --> Graf["📊 Grafana (:3001)<br/>Overview &amp; Resilience"]

    class User,Web browser
    class GW gateway
    class ID,CAT,CART,INV,PAY,NOTIF service
    class ORD saga
    class DB_ID,DB_CAT,DB_CART,DB_INV,DB_ORD,DB_PAY,DB_NOTIF db
    class Redis redis
    class Kafka kafka
    class Prom,Graf obs
```

### 🔄 Order Checkout, Payment & Failure Recovery Flow

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant GW as 🚪 api-gateway
    participant Ord as 🎯 order-service (Saga)
    participant Inv as 📊 inventory-service
    participant Pay as 💳 payment-service
    participant Kafka as 🪵 Kafka + Outbox
    participant Notif as 🔔 notification-service

    Customer->>GW: POST /api/v1/orders (Idempotency-Key)
    GW->>Ord: Verified JWT + X-User-Id + X-Correlation-Id
    Ord->>Ord: Save Order(PENDING) + SellerSubOrders + Outbox

    Ord->>Inv: Reserve Stock (sorted SKUs + atomic SQL)
    Inv-->>Ord: RESERVED (expires_at = 15m)
    Ord->>Ord: Update Status -> PAYMENT_PENDING

    Ord->>Pay: Process Payment (Idempotency-Key = orderId)

    rect rgba(22, 163, 74, 0.12)
        alt Payment Succeeded
            Pay-->>Ord: SUCCEEDED
            Ord->>Inv: Confirm Reservation
            Ord->>Ord: Save Order(CONFIRMED) + Outbox(order.confirmed)
            Ord-->>Customer: 201 / 202 Order Confirmed
            Kafka->>Notif: Send confirmation email & bell alert
        end
    end

    rect rgba(220, 38, 38, 0.12)
        alt Payment Declined
            Pay-->>Ord: FAILED
            Ord->>Inv: Release Reserved Stock
            Ord->>Ord: Save Order(CANCELLED) + Outbox(order.cancelled)
            Kafka->>Notif: Send cancellation alert
        end
    end

    rect rgba(245, 158, 11, 0.14)
        alt Gateway Timeout / 5xx / Circuit Open
            Pay-->>Ord: UNKNOWN
            Ord->>Ord: Save Order(PAYMENT_UNKNOWN)
            Note over Ord,Pay: Background schedulers verify final status<br/>before either Confirming or Releasing stock
        end
    end
```

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## 🧩 Microservices Catalog

| Module | Port | Core Responsibility | Storage |
| :--- | :---: | :--- | :--- |
| [api-gateway](./services/api-gateway) | `8080` | JWT signature check, strips client-spoofed `X-User-*` headers, Redis token-bucket rate limit (`429`), OpenAPI aggregation | Redis 7 |
| [identity-service](./services/identity-service) | `8081` | Auth, BCrypt passwords, SHA-256 refresh rotation + family theft revocation, seller onboarding, addresses | `identity_db` |
| [catalog-service](./services/catalog-service) | `8082` | Categories, seller listings, JPA specifications search/filter/sort, typed Redis caching & write eviction | `catalog_db` + Redis |
| [cart-service](./services/cart-service) | `8083` | Customer cart enrichment, multi-seller sub-totals, clears cart async on `commerceadda.order.confirmed` | `cart_db` |
| [inventory-service](./services/inventory-service) | `8084` | Stock balances, concurrency-safe conditional reservations, `15m` expiry cleanup, movement audit ledger | `inventory_db` |
| [order-service](./services/order-service) | `8085` | Checkout snapshots, Parent Order + Seller Sub-Orders, idempotency keys, Saga orchestration & recovery | `order_db` |
| [payment-service](./services/payment-service) | `8086` | Simulated charge provider, HMAC-SHA256 webhooks, `UNKNOWN` reconciliation scheduler, refunds | `payment_db` |
| [notification-service](./services/notification-service) | `8087` | Isolated Kafka consumer for in-app bell alerts & emails (never blocks or rolls back checkout) | `notification_db` |
| [common-events](./contracts/common-events) | — | Shared versioned `EventEnvelope`, `KafkaTopics` constants, and `MarketplaceEvents` Java records | Library JAR |
| [frontend](./frontend) | `5173` | Storefront, Discovery, Multi-Seller Cart/Checkout, Seller Portal & Admin Console | Browser / Nginx |

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## ⚡ Quick Start

### 1. Prerequisites
- **Java 21**, **Maven 3.9+**, **Node.js 22+**, **pnpm 10+**, and **Docker Desktop / Docker Engine**

### 2. Start PostgreSQL, Redis, Kafka, Prometheus & Grafana
Starts all 7 isolated PostgreSQL databases ([init-databases.sql](./scripts/init-databases.sql)), Redis 7, Kafka KRaft, Prometheus (`alerts.yml`), and Grafana dashboards:
```bash
cp .env.example .env
docker compose -f infrastructure/docker-compose.yml --env-file .env up -d
```

### 3. Run & Test Backend Modules
```bash
# Install shared Kafka event contracts locally
mvn -B -f contracts/common-events/pom.xml test install

# Run full unit + real Testcontainers tests for any service (example: order-service)
mvn -B -f services/order-service/pom.xml test

# Start any service locally with the local profile
cd services/identity-service && mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### 4. Run & Test Frontend (`frontend/`)
```bash
pnpm install
pnpm lint:web
pnpm test:web
pnpm build:web
pnpm --dir frontend test:e2e   # Chromium Playwright E2E suite
pnpm dev:web                   # Opens http://localhost:5173
```

### ✅ Verified Test & Check Scorecard

| Layer | Suite / Check | Observed Result |
| :--- | :--- | :---: |
| **Backend Microservices (8)** | `mvn test` with real Docker Testcontainers (`PostgreSQL 16`, `Kafka`, `Redis 7`) | **81 / 81 Passed** |
| **Frontend Unit & UI** | `pnpm lint:web` + `pnpm test:web` (Vitest) + `pnpm build:web` | **9 / 9 Passed** |
| **End-to-End Browser** | `pnpm --dir frontend test:e2e` (Chromium Light/Dark, Catalog, Auth, Mobile `375px`) | **3 / 3 Passed** |
| **Infrastructure & Load** | `docker compose config -q`, `terraform validate` (`aws v5.100.0`), `grafana/k6 inspect` | **All Valid** |

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## 🧠 System Design Q&A (In Simple Words)

Plain, everyday answers explaining how all parts of **CommerceAdda** fit together—easy to read before any interview or architecture review.

<details>
<summary><strong>1. Why did we build 8 small services instead of 1 big backend app?</strong></summary>

Because different parts of an online store change and grow differently:
- Thousands of shoppers browse products (`catalog-service`), while far fewer people actually hit checkout (`order-service`, `payment-service`).
- With separate services, we can scale or cache `catalog-service` heavily without touching payments or stock locking.
- If the email sender (`notification-service`) crashes, customers can still browse, pay, and place orders smoothly.

</details>

<details>
<summary><strong>2. What happens when one customer buys items from two different sellers in the same cart?</strong></summary>

Imagine buying shoes from **Seller A** and a backpack from **Seller B** in one checkout:
- `order-service` creates **1 Parent Order** (`OrderEntity`) for the customer's total payment and receipt.
- Inside that order, it creates **2 Seller Sub-Orders** (`SellerSubOrderEntity`)—one for Seller A and one for Seller B.
- The customer pays once, while Seller A only sees and ships the shoes (`SellerOrdersPage`) and Seller B only sees and ships the backpack—each with independent shipping tracking!

</details>

<details>
<summary><strong>3. What if the Payment Gateway hangs or times out right after the customer tries to pay?</strong></summary>

When a payment call times out (`504` / socket timeout), **we do not know** if the bank took the money or not!
- If we blindly say *"Payment Failed"* and cancel the order, the customer might actually get charged with no order.
- If we blindly retry charging, the customer might get charged **twice**.
- **CommerceAdda's fix:** We mark the payment as `UNKNOWN` and the order as `PAYMENT_UNKNOWN`, hold the reserved stock safely, and let our background job (`PaymentReconciliationScheduler` + `SagaRecoveryScheduler`) verify the real final bank answer before confirming or cancelling.

</details>

<details>
<summary><strong>4. What if our server saves an order in PostgreSQL and crashes right before telling Kafka?</strong></summary>

If you write to PostgreSQL and then try to send a Kafka message separately, a crash in between means your order is saved in the database, **but Kafka never hears about it**.
- **CommerceAdda's fix (Transactional Outbox):** Inside the exact same database transaction where we save the Order, we also insert a row into `outbox_events`.
- Either both save together, or neither saves!
- A background relay worker ([OutboxRelayService.java](./services/order-service/src/main/java/com/commerceadda/order/kafka/OutboxRelayService.java)) picks up pending rows and pushes them reliably to Kafka even after a crash.

</details>

<details>
<summary><strong>5. Why does <code>order-service</code> coordinate checkout steps instead of letting services just chain Kafka messages blindly?</strong></summary>

When money and inventory are involved, debugging *"where did my order get stuck?"* across 5 random services is very painful.
- Having `order-service` act as the **conductor (Orchestrated Saga)** keeps the entire checkout state machine in one place (`SagaInstanceEntity`: `PENDING` -> `INVENTORY_RESERVED` -> `PAYMENT_PENDING` -> `CONFIRMED` / `COMPENSATING` -> `CANCELLED`).
- Meanwhile, side tasks like clearing the cart (`cart-service`) and sending emails (`notification-service`) simply react to finished Kafka events asynchronously.

</details>

<details>
<summary><strong>6. If the email/notification server goes down, does checkout break or roll back a customer's paid order?</strong></summary>

**No, never!**
- `notification-service` runs completely separately and listens only to finished Kafka events (`commerceadda.order.confirmed`, `commerceadda.order.cancelled`, `commerceadda.payment.failed`).
- It never sends failure events back to `order-service`. If email sending fails, `notification-service` retries locally and records failed alerts cleanly without ever cancelling or delaying a customer's paid order.

</details>

<details>
<summary><strong>7. How does Redis make product browsing fast without showing old prices when a seller updates a product?</strong></summary>

We use **Cache-Aside + Evict on Write** in `catalog-service` ([CatalogCacheConfig.java](./services/catalog-service/src/main/java/com/commerceadda/catalog/config/CatalogCacheConfig.java)):
- When shoppers load categories or open `/products/slug/...`, `catalog-service` saves the response in Redis for 5 minutes (`@Cacheable`) so repeat visitors skip PostgreSQL completely.
- As soon as a seller updates a price or title (`@CacheEvict`), Spring deletes that stale key from Redis right away so the very next shopper sees the fresh price from PostgreSQL.

</details>

<details>
<summary><strong>8. How do we stop bots or traffic spikes from crashing login or checkout endpoints?</strong></summary>

At the front door (`api-gateway`), [RedisRateLimitGatewayFilterFactory.java](./services/api-gateway/src/main/java/com/commerceadda/gateway/filter/RedisRateLimitGatewayFilterFactory.java) runs a **Token Bucket limiter** in Redis:
- Sensitive routes like `/api/v1/auth/**` allow tight traffic (`5 req/sec`, `10` burst), while product browsing allows higher traffic (`60 req/sec`, `120` burst).
- Anyone exceeding the bucket gets blocked cleanly at the edge with `429 Too Many Requests` before touching backend databases.
- If Redis itself goes down, the filter **fails open** with a warning log instead of locking real shoppers out.

</details>

<details>
<summary><strong>9. What if Kafka delivers the same message twice, or delivers broken JSON?</strong></summary>

Kafka gives *"at-least-once"* delivery, meaning duplicate messages can arrive during network retries:
- Every consumer saves handled `event_id` keys inside a `processed_events` table in the same database transaction as its update. Duplicates are ignored safely!
- If a message has corrupted JSON or keeps failing after 3 retries, Kafka routes it to a **Dead-Letter Topic (`*.dlq`)** so one bad message never jams the queue.

</details>

<details>
<summary><strong>10. How does deployment to AWS avoid storing permanent AWS passwords inside GitHub?</strong></summary>

Instead of pasting static `AWS_ACCESS_KEY_ID` / `SECRET_ACCESS_KEY` secrets into GitHub:
- Terraform registers an **AWS OIDC Identity Provider** trusted only by this GitHub repository ([security_secrets_iam.tf](./infrastructure/terraform/security_secrets_iam.tf)).
- When [deploy-aws.yml](./.github/workflows/deploy-aws.yml) runs, GitHub asks AWS for a short-lived temporary token valid only for that workflow run—pushing Docker images to ECR, syncing the React app to S3 + CloudFront, and updating ECS tasks safely.

</details>

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## ⚙️ Low-Level Design (LLD) Q&A (In Simple Words)

Plain, everyday answers explaining the exact engineering tricks inside our Java classes, SQL tables, and React code.

<details>
<summary><strong>1. Two people click "Buy" on the last 1 headphone at the exact same millisecond. How do we stop overselling?</strong></summary>

Instead of reading stock into Java, checking `if (qty >= 1)`, and saving later (which breaks when two threads run together), [InventoryItemRepository.java](./services/inventory-service/src/main/java/com/commerceadda/inventory/repository/InventoryItemRepository.java) runs one **atomic conditional SQL update**:
```sql
UPDATE inventory_items
   SET available_qty = available_qty - :qty,
       reserved_qty  = reserved_qty + :qty,
       version       = version + 1
 WHERE product_id = :productId
   AND available_qty >= :qty
```
PostgreSQL locks that single row during the `UPDATE`. Shopper #1 updates `1` row and wins. Shopper #2 immediately sees `0` available, updates `0` rows, and gets rejected—plus a DB `CHECK (available_qty >= 0)` rule makes negative stock impossible!

</details>

<details>
<summary><strong>2. Two shoppers buy Item A and Item B at the same time—how do we avoid database deadlocks?</strong></summary>

If Shopper 1 locks **Item A then Item B**, while Shopper 2 locks **Item B then Item A**, both database transactions can freeze forever waiting on each other (deadlock).
- In [InventoryReservationService.java](./services/inventory-service/src/main/java/com/commerceadda/inventory/service/InventoryReservationService.java), `aggregateAndSortByProduct(...)` sorts all product IDs into a **consistent `TreeMap` order** before running any `UPDATE`.
- Because everyone always locks `A` before `B`, circular deadlocks cannot happen.

</details>

<details>
<summary><strong>3. What if a customer double-clicks "Place Order" or their Wi-Fi drops and retries?</strong></summary>

The frontend ([CheckoutPage.tsx](./frontend/src/pages/customer/CheckoutPage.tsx)) creates one unique `Idempotency-Key` UUID per checkout attempt and keeps reusing that key on retries.
- In [OrderService.java](./services/order-service/src/main/java/com/commerceadda/order/service/OrderService.java), `order_db.idempotency_keys` stores that key alongside a hash of the request payload and the saved response.
- If the exact same request arrives again, `order-service` returns the saved first order instead of creating a duplicate order!

</details>

<details>
<summary><strong>4. Why do we keep HTTP calls OUTSIDE <code>@Transactional</code> database blocks in Java?</strong></summary>

Suppose `checkout()` had `@Transactional` around the whole method while calling `paymentClient.processPayment()` over HTTP:
- Every thread waiting 3 seconds for a slow payment provider keeps a PostgreSQL connection locked the whole time!
- Soon your HikariCP pool (`25` max connections) runs empty, and even simple `GET /orders` pages stall.
- Instead, [OrderSagaOrchestrator.java](./services/order-service/src/main/java/com/commerceadda/order/service/OrderSagaOrchestrator.java) uses `TransactionTemplate` (`writeTx`) only for tiny, fast DB updates—keeping slow HTTP calls strictly **outside** database transactions.

</details>

<details>
<summary><strong>5. On the frontend, why do multiple <code>401</code> errors share one single refresh request?</strong></summary>

When a page opens, React might send 3 API calls at the exact same moment. If your short-lived access token just expired:
- If all 3 calls hit `POST /api/v1/auth/refresh` separately, call #1 rotates the refresh token, and calls #2 & #3 send the **already-revoked old token**—tricking the backend into thinking a hacker replayed a stolen cookie!
- Our Axios client ([apiClient.ts](./frontend/src/lib/apiClient.ts)) uses a **single-flight promise lock**: call #1 refreshes once while calls #2 and #3 wait in a queue and replay cleanly with the new token.

</details>

<details>
<summary><strong>6. How do we catch stolen Refresh Tokens without saving raw tokens in PostgreSQL?</strong></summary>

Think of refresh tokens like single-use movie tickets grouped by family:
- In [AuthService.java](./services/identity-service/src/main/java/com/commerceadda/identity/service/AuthService.java), we never save the raw cookie string in `identity_db`—only its **SHA-256 hash** and a `token_family_id`.
- Every `/refresh` revokes the used token (`revoked_at`) and hands out a fresh one in the same family.
- If someone later tries to reuse an old revoked token hash, we know a copy leaked, so we revoke the **entire token family** (`@Transactional(noRollbackFor = ApiException.class)` commits the revocation before returning `401`).

</details>

<details>
<summary><strong>7. What stops a hacker from faking <code>X-User-Id</code> or <code>X-User-Roles: ADMIN</code> headers?</strong></summary>

Microservices trust `X-User-Id` and `X-User-Roles` headers injected by `api-gateway`. What if a client attaches `X-User-Roles: ADMIN` manually in Postman?
- First thing inside [GatewayJwtAuthWebFilter.java](./services/api-gateway/src/main/java/com/commerceadda/gateway/filter/GatewayJwtAuthWebFilter.java), the Gateway **strips out** all incoming `X-User-Id`, `X-User-Roles`, `X-User-Email`, and `X-Seller-Id` headers on **every** request (even anonymous ones).
- Only after checking the real cryptographic JWT signature does it attach trusted headers.

</details>

<details>
<summary><strong>8. If two copies of <code>order-service</code> run at once, won't both pick up and double-send the same Outbox row?</strong></summary>

No—because `OutboxEventRepository` queries pending rows using PostgreSQL **`FOR UPDATE SKIP LOCKED`**:
- Server #1 locks rows `1..50`.
- When Server #2 polls a split second later, `SKIP LOCKED` tells PostgreSQL: *"skip rows already locked by Server #1 and hand me rows `51..100`."*
- Both servers publish cleanly in parallel without waiting or sending duplicate events.

</details>

<details>
<summary><strong>9. Why do our services retry failed catalog reads automatically, but NOT retry failed payment charges?</strong></summary>

In [ResilientClientExecutor.java](./services/order-service/src/main/java/com/commerceadda/order/client/ResilientClientExecutor.java):
- Reading product details (`CatalogClient`, `CartClient`, `IdentityClient`) is safe to repeat (`executeRead`: **3 retries** on network timeouts/`5xx`, ignoring normal `4xx` responses).
- Charging a card or reserving stock (`PaymentClient.processPayment`, `InventoryClient.reserveStock`) changes state, so we wrap them only in a **CircuitBreaker** (`executeCircuitBroken`) without blind retries. If downstream keeps failing (`50%` error rate), the breaker opens and returns `UNKNOWN` / `UNAVAILABLE` safely!

</details>

<details>
<summary><strong>10. Why is <code>orderId</code> used as the Kafka partition key for order events?</strong></summary>

Kafka only guarantees strict message order **inside a single partition**, not across different partitions.
- Setting the Kafka key to `orderId` in `OutboxRelayService` forces every event for Order #123 (`order.created` -> `order.confirmed` or `order.cancelled`) onto the **same Kafka partition**.
- That guarantees `notification-service` and `cart-service` never handle *"Order Cancelled"* before *"Order Created"*.

</details>

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## ☁️ AWS Cloud Blueprint

Modular Terraform IaC in [infrastructure/terraform/](./infrastructure/terraform/versions.tf) prepares full multi-AZ AWS infrastructure (validated cleanly without auto-provisioning live cloud resources):
- **Edge & Frontend:** Private **S3** bucket + **CloudFront** (`OAC`) proxying `/api/*` directly to the **Application Load Balancer**, paired with **Route 53** + **ACM** TLS certificates (regional cert for ALB + `us-east-1` cert for CloudFront).
- **Compute & Service Discovery:** Multi-stage non-root **Dockerfiles** pushed to **Amazon ECR** (`max 10 images`) + **ECS Fargate** services in private subnets resolving each other via **AWS Cloud Map** (`commerceadda.local:8081–8087`) and streaming trace logs to **CloudWatch**.
- **Stateful & Security Tier:** **RDS PostgreSQL 16**, **ElastiCache Redis 7**, **Amazon MSK (Kafka 3.6)** in private data subnets, with secrets injected from **AWS Secrets Manager** and passwordless deployment via **GitHub Actions AWS OIDC** ([deploy-aws.yml](./.github/workflows/deploy-aws.yml)).

<img src="./docs/assets/divider.svg" alt="" width="100%" />

## 📚 Complete Documentation Map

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

<div align="center">
  <br/>
  <a href="#top">⬆️ <strong>Back to Top</strong></a>
</div>
