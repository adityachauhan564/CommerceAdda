# 03 — Service Boundaries, Data Ownership & Trade-Offs

## 1. Service Responsibility Matrix

| Service | Primary Responsibility | Sync Dependencies | Async Events Published | Async Events Consumed |
| :--- | :--- | :--- | :--- | :--- |
| **`api-gateway`** | Routing, JWT validation, CORS, Redis rate limiting, `X-Correlation-Id`, RFC 7807 errors | All backend services | None | None |
| **`identity-service`** | Registration, login/logout, JWT + hashed refresh tokens, RBAC (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`), seller onboarding, addresses | None | None (optional `seller.approved` later) | None |
| **`catalog-service`** | Products, categories, images, attributes, seller ownership validation, search/filter/pagination | None | None | None |
| **`cart-service`** | Active customer cart lifecycle, item quantities, availability validation | `catalog-service`, `inventory-service` | None | `order.created` (optional cart clear) |
| **`inventory-service`** | SKU stock levels (`available`, `reserved`), atomic reservations, expiry job, stock movement ledger | None | `inventory.reserved`, `inventory.rejected` | `order.created`, `inventory.release.requested` |
| **`order-service`** | Checkout, Parent Order + Seller Sub-Orders, immutable snapshots, Saga orchestrator, outbox | `cart-service`, `catalog-service` | `order.created`, `payment.initiated`, `inventory.release.requested`, `order.confirmed`, `order.cancelled`, `notification.requested` | `inventory.reserved`, `inventory.rejected`, `payment.succeeded`, `payment.failed` |
| **`payment-service`** | Payment state machine, idempotency, simulated provider, signed webhooks, refunds, reconciliation | External/Simulated Provider | `payment.succeeded`, `payment.failed` | `payment.initiated` |
| **`notification-service`** | In-app notifications, email adapter, user preferences, delivery history, DLQ handling | Email Adapter (MailHog/SMTP) | None | `order.confirmed`, `order.cancelled`, `payment.succeeded`, `payment.failed`, `notification.requested` |

---

## 2. Bounded Context Definitions & Service Split Evaluation

### Core Bounded Contexts

1. **Identity & Access Context (`identity-service`)**
   - *Deserves independent deployment & DB?* **Yes.** Security-critical boundary with distinct scaling, strict PII/credential isolation, and zero reason to couple auth schemas to commerce transactions.
2. **Catalog Context (`catalog-service`)**
   - *Deserves independent deployment & DB?* **Yes.** Read-heavy workload (10x–100x reads vs. writes), cacheable in Redis, and explicitly separated from Inventory so high-frequency stock mutations never lock product metadata tables.
3. **Cart Context (`cart-service`)**
   - *Deserves independent deployment & DB?* **Evaluated Yes (with caution).** Cart is ephemeral/high-churn and read/written before checkout. Separating `cart-service` isolates pre-checkout browsing traffic from `order-service` ACID transactions. *(Trade-off: adds one extra network hop at checkout, mitigated by clean REST timeouts.)*
4. **Inventory Context (`inventory-service`)**
   - *Deserves independent deployment & DB?* **Yes.** Stock reservation requires strict row-level concurrency control, conditional SQL updates, and reservation expiry scheduling—completely different contention profile from Catalog.
5. **Order & Saga Context (`order-service`)**
   - *Deserves independent deployment & DB?* **Yes.** Owns the Parent Order + Seller Sub-Order lifecycle, price/address snapshots, and the Saga state machine + Transactional Outbox.
6. **Payment Context (`payment-service`)**
   - *Deserves independent deployment & DB?* **Yes.** Highest compliance and audit sensitivity; isolates external provider latencies, webhook signature verification, and reconciliation jobs.
7. **Notification Context (`notification-service`)**
   - *Deserves independent deployment & DB?* **Yes.** Purely asynchronous consumer; isolating it guarantees that slow SMTP/email providers never degrade checkout throughput.

### Future Modules (Not Separate Services in MVP)
- **Shipping Module:** Will subscribe to `order.confirmed` via Kafka when carrier label/tracking integrations are needed.
- **Promotions Module:** Will plug into `cart-service` / `order-service` price calculation when coupon/discount rules are introduced.

---

## 3. Database Ownership Matrix

> **Rule:** Strict Database-per-Service. Zero cross-service SQL joins, zero shared schemas.

| Service | PostgreSQL Database | Primary Tables (Flyway-managed) | Redis Keyspace (if any) |
| :--- | :--- | :--- | :--- |
| `identity-service` | `identity_db` | `users`, `user_roles`, `sellers`, `addresses`, `refresh_tokens` | None |
| `catalog-service` | `catalog_db` | `products`, `categories`, `product_categories`, `product_images`, `product_attributes` | `catalog:product:*`, `catalog:list:*` |
| `cart-service` | `cart_db` | `carts`, `cart_items` | `cart:user:{userId}` (read-through cache) |
| `inventory-service` | `inventory_db` | `inventory_items`, `inventory_reservations`, `stock_movements`, `processed_events` | None |
| `order-service` | `order_db` | `orders`, `seller_sub_orders`, `order_items`, `order_status_history`, `saga_instances`, `outbox_events`, `processed_events`, `idempotency_keys` | None |
| `payment-service` | `payment_db` | `payments`, `payment_attempts`, `webhook_events`, `outbox_events`, `processed_events` | None |
| `notification-service` | `notification_db` | `notifications`, `notification_preferences`, `processed_events` | None |
| `api-gateway` | None (stateless) | None | `ratelimit:{ip_or_user}` |

---

## 4. Synchronous vs. Asynchronous Communication Matrix

| Caller → Callee | Protocol | Pattern | Justification |
| :--- | :--- | :--- | :--- |
| `frontend/` → `api-gateway` | HTTPS REST | Sync | Interactive UI requests require immediate responses. |
| `cart-service` → `catalog-service` | HTTP REST | Sync (Resilience4j) | User adding to cart needs immediate price/active-status check. |
| `cart-service` → `inventory-service` | HTTP REST | Sync (Resilience4j) | Immediate UX feedback if requested quantity exceeds stock. |
| `order-service` → `catalog-service` | HTTP REST | Sync (Resilience4j) | Fetch authoritative product title/price/sellerId for order snapshot at checkout. |
| `order-service` → `inventory-service` | Kafka | Async (Saga + Outbox) | Decoupled reservation step with durable retry & compensation. |
| `order-service` → `payment-service` | Kafka | Async (Saga + Outbox) | Payment provider latency must not hold open DB connections or block threads. |
| `order-service` → `notification-service` | Kafka | Async (Fire-and-forget) | Notification failures must never affect order completion. |

---

## 5. Microservices vs. Modular Monolith Trade-Offs

| Dimension | Modular Monolith | CommerceAdda Microservices |
| :--- | :--- | :--- |
| **Operational Complexity** | Low (1 process, 1 DB, 1 deploy) | Higher (8 services, 7 DBs, Kafka, Gateway, OTel) |
| **Data Consistency** | Simple local ACID transactions | Eventual consistency (Saga, Outbox, Idempotency) |
| **Network & Latency** | In-process method calls (nanoseconds) | HTTP/Kafka hops (milliseconds + serialization + retries) |
| **Fault Isolation** | One memory leak or thread exhaustion can crash the app | Payment/Notification failures are isolated from Catalog/Cart |
| **Independent Scaling** | Must scale entire app together | Scale `catalog-service` for read spikes independently |
| **Why Microservices Here?** | Better for fast small-team MVP | Directly demonstrates distributed systems, Saga, Outbox, Kafka, and fault tolerance—the primary goal of CommerceAdda |
