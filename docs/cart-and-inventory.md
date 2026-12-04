# CommerceAdda — Cart & Inventory Services Architecture (`Phase 6`)

The **Cart Service (`:8083`, `cart_db`)** and **Inventory Service (`:8084`, `inventory_db`)** separate low-contention shopper convenience state from high-contention sellable stock invariants.

---

## 1. Service Responsibilities & Boundaries

### 1.1 Inventory Service (`services/inventory-service`)
- **System of record** for sellable stock (`available_qty`), reserved stock (`reserved_qty`), time-bounded checkout reservations (`inventory_reservations`), and an append-only audit ledger (`stock_movements`).
- Enforces **database constraints** (`available_qty >= 0`, `reserved_qty >= 0`) via Flyway schema `V2__inventory_schema.sql` alongside optimistic locking (`@Version`) and atomic SQL predicates.
- Seeds deterministic stock (`V3__inventory_seed_data.sql`) aligned with `catalog-service`'s seeded products (`33333333-...001` through `004`).

### 1.2 Cart Service (`services/cart-service`)
- Owns shopper carts (`carts`) and line quantities (`cart_items`) keyed uniquely by `(cart_id, product_id)` (`V2__cart_schema.sql`).
- Does **not** duplicate product titles, prices, or stock counts in `cart_db`. Instead, it enriches responses synchronously over `RestClient` from `catalog-service` and `inventory-service` with explicit connect/read timeouts (`app.clients.connect-timeout-ms`, `app.clients.read-timeout-ms`) and forwards `X-Correlation-Id`.
- Groups enriched items by `sellerId` so checkout (`order-service`) can split multi-vendor carts into per-seller orders cleanly.

---

## 2. Concurrency & Consistency Design

### 2.1 Conditional Atomic SQL vs. Pessimistic / Optimistic Locking
| Approach | Mechanism | Tradeoff for Inventory Hotspots |
| :--- | :--- | :--- |
| Optimistic (`@Version` read-then-save) | Retries on `OptimisticLockingFailureException` | High failure rate under flash-sale contention on popular SKUs |
| Pessimistic (`SELECT ... FOR UPDATE`) | Holds explicit row lock for full transaction | Longer lock durations if mixed with extra ORM round trips |
| **Conditional Atomic SQL (`UPDATE ... WHERE available_qty >= :qty`)** (Used here) | Single PostgreSQL `UPDATE` checking predicate atomically while incrementing `version` | Short row-level write lock, zero lost updates, no stale-read retry loop needed |

### 2.2 Multi-Item Deadlock Prevention
When reserving multiple products in `InventoryReservationService`, line items are aggregated and ordered canonically in a `TreeMap<UUID, Integer>` (sorted ascending by `productId`). Because every concurrent order acquires row locks on `inventory_items` in the same deterministic `UUID` order, circular lock-wait deadlocks are eliminated.

### 2.3 `(order_id, product_id)` Idempotency & Saga Compensation
- **Idempotency (`uk_inventory_reservations_order_product`):** If `order-service` retries `POST /api/v1/inventory/reservations` with the same `orderId` sequentially or concurrently, duplicate inserts fail the unique constraint, `TransactionTemplate` rolls back any speculative stock decrement cleanly, and the handler verifies matching items/quantities before returning `200 OK` (or `409 Conflict` if payload differs).
- **State Machine:**
  - `RESERVED` -> `CONFIRMED`: clears `reserved_qty` after payment capture (`CONFIRM` movement); idempotent if already `CONFIRMED`.
  - `RESERVED` -> `RELEASED`: restores `available_qty` and clears `reserved_qty` on payment/order cancellation (`RELEASE` movement). Rejected with `409` if already `CONFIRMED`.
  - `RESERVED` -> `EXPIRED`: `ReservationExpiryScheduler` (`app.inventory.expiry-interval-ms`, default `30000` ms) calls `expireStaleReservations` to reclaim reservations past `expires_at` (`app.inventory.reservation-ttl-seconds`, default `900` s), recording an `EXPIRE` movement.

### 2.4 Why Cart Writes Avoid Holding DB Locks Across HTTP Calls
`CartService` calls `CatalogClient` and `InventoryClient` **outside** database write transactions whenever possible and isolates short persistence commits inside `TransactionTemplate` blocks, keeping HikariCP connections free during upstream network I/O. If downstream `catalog-service` or `inventory-service` times out or returns `5xx`, `cart-service` fails fast with RFC 7807 `503 Service Unavailable`.

---

## 3. Sample Usage via API Gateway (`:8080`)

### Check Public Product Availability
```bash
curl -s http://localhost:8080/api/v1/inventory/products/33333333-3333-3333-3333-333333333001
```

### Add Item to Customer Cart & Validate Checkout
```bash
curl -X POST http://localhost:8080/api/v1/cart/items \
  -H "Authorization: Bearer <CUSTOMER_JWT>" \
  -H "Content-Type: application/json" \
  -d '{"productId":"33333333-3333-3333-3333-333333333001","quantity":2}'

curl -X POST http://localhost:8080/api/v1/cart/validate \
  -H "Authorization: Bearer <CUSTOMER_JWT>"
```

### Seller Initialize / Adjust Stock
```bash
curl -X PUT http://localhost:8080/api/v1/seller/inventory/33333333-3333-3333-3333-333333333005 \
  -H "Authorization: Bearer <SELLER_JWT>" \
  -H "Content-Type: application/json" \
  -d '{"sku":"CA-DEMO-005","initialAvailableQty":25}'
```

---

## 4. Interview Q&A Notes
1. **Why reserve stock during checkout instead of subtracting permanently on "Add to Cart"?**
   - Carts are abandoned constantly; reserving in cart lets attackers or window shoppers lock out inventory. Short-TTL checkout reservations protect conversion while recovering abandoned payments automatically via expiry.
2. **How do you prevent double-decrementing stock if an Order Service retry arrives while the first request is in flight?**
   - `reserveAtomic` locks the `inventory_items` row first, forcing the concurrent retry to wait; when the second transaction later attempts to insert `(order_id, product_id)`, the unique index raises `DataIntegrityViolationException`, rolling back the second decrement cleanly before reading and returning the committed reservation.
3. **Why keep pricing out of `cart_db`?**
   - Cart views must reflect live seller price changes, stock availability, and deactivation status directly from authoritative services (`catalog-service` and `inventory-service`) rather than stale copies.
