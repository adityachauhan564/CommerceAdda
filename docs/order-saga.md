# CommerceAdda — Order Service & Orchestrated Saga (`Phase 7`)

The **Order Service (`:8085`, `order_db`)** owns the customer checkout transaction, multi-vendor order splitting (**Parent Order + Seller Sub-Orders**), immutable pricing/address snapshots, checkout idempotency, outbox events, and the **Orchestrated Saga** with automatic `PAYMENT_UNKNOWN` recovery.

---

## 1. Domain Model & Snapshots (`V2__order_schema.sql`)

| Table | Purpose |
| :--- | :--- |
| `orders` | Parent order owned by a customer (`user_id`), total pricing breakdown (`subtotal_amount`, `tax_amount`, `shipping_amount`, `total_amount`), and immutable `shipping_*` address snapshot. |
| `seller_sub_orders` | Per-seller sub-order split (`UNIQUE (order_id, seller_id)`) allowing independent fulfillment (`CONFIRMED -> PACKING -> SHIPPED -> DELIVERED`). |
| `order_items` | Immutable line snapshots (`sku`, `title`, `slug`, `image_url`, `unit_price`, `line_total`) immune to future catalog price edits. |
| `order_status_history` | Append-only audit trail of every parent order transition (`from_status`, `to_status`, `reason`, `actor_id`). |
| `saga_instances` | Persistent orchestrator state (`current_step`, `status`, `retry_count`, `next_retry_at`) driving automatic recovery. |
| `outbox_events` | ACID-persisted domain events (`order.created`, `inventory.reserved`, `payment.initiated`, `payment.succeeded`, `payment.failed`, `inventory.release.requested`, `order.confirmed`, `order.cancelled`) ready for Track 9 Kafka relay. |
| `idempotency_keys` | Enforces checkout idempotency per `(user_id, idempotency_key)` with SHA-256 `request_hash` verification. |

---

## 2. Pricing Split & Transaction Boundaries

1. **Authoritative Catalog & Address Lookup:** `OrderService` resolves items (explicit request list or customer cart via `CartClient`) and fetches live prices, `active` flags, and seller IDs from `CatalogClient` — ignoring client pricing completely.
2. **Per-Seller Total Calculation:** `OrderPricingService` groups lines by `sellerId`, computes subtotal, GST tax (`app.order.tax-rate`, default `18%`), and shipping (`0.00` when seller subtotal meets `app.order.free-shipping-threshold`, else `app.order.flat-shipping-fee`), summing sub-orders so Parent Order totals match `sum(sellerSubOrders)` to the cent.
3. **No DB Locks Held Over Network Calls:** Downstream calls to `InventoryClient` (`POST /api/v1/inventory/reservations` with internal `SYSTEM` JWT) and `PaymentClient` execute outside `TransactionTemplate` blocks so HikariCP connections are never held open during slow network calls.

---

## 3. Orchestrated Saga State Machine & `PAYMENT_UNKNOWN` Handling

```text
PENDING
  ├─(inventory rejected/unavailable)──> CANCELLED
  └─(inventory reserved)──────────────> INVENTORY_RESERVED ─> PAYMENT_PENDING
        ├─(payment SUCCEEDED)─────────> CONFIRMED (sub-orders -> CONFIRMED, inventory confirmed)
        ├─(payment FAILED)────────────> COMPENSATING ─(release inventory)─> CANCELLED
        └─(timeout / 5xx / 202)───────> PAYMENT_UNKNOWN (Saga: WAITING_RECOVERY)
              ├─(reconcile SUCCEEDED)─> CONFIRMED (confirm inventory)
              └─(reconcile FAILED)────> COMPENSATING ─(release inventory)─> CANCELLED
```

### Why `PAYMENT_UNKNOWN` Never Blindly Cancels Orders
If a payment gateway request times out or returns `5xx`, the charge may have succeeded at the provider after the response socket dropped. Releasing stock or cancelling immediately would risk **delivering nothing while having captured money**, or **overselling reserved items**. Instead:
1. `order-service` moves the order to `PAYMENT_UNKNOWN` (`SagaStep.PAYMENT_RECONCILIATION`, `SagaStatus.WAITING_RECOVERY`) and leaves inventory reservations intact until TTL or resolution.
2. `SagaRecoveryScheduler` (plus `POST /api/v1/admin/orders/{orderId}/reconcile`) queries `GET /api/v1/payments/orders/{orderId}`:
   - Only when reconciliation confirms `SUCCEEDED` does it confirm inventory and mark sub-orders `CONFIRMED`.
   - Only when reconciliation confirms `FAILED` (or `404` unrecorded intent) does it compensate via `InventoryClient.releaseReservations`.
   - While still uncertain, `retryCount` increments with exponential backoff (`app.order.saga-recovery-delay-seconds`).

---

## 4. Sample Usage via API Gateway (`:8080`)

### Place Idempotent Multi-Seller Checkout Order
```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Authorization: Bearer <CUSTOMER_JWT>" \
  -H "Idempotency-Key: checkout-uuid-1234" \
  -H "Content-Type: application/json" \
  -d '{"shippingAddressId":"<ADDRESS_UUID>","paymentMethod":"CARD"}'
```

### Seller Fulfill Sub-Order
```bash
curl -X PATCH http://localhost:8080/api/v1/seller/orders/<SUB_ORDER_UUID>/status \
  -H "Authorization: Bearer <SELLER_JWT>" \
  -H "Content-Type: application/json" \
  -d '{"status":"SHIPPED","trackingNumber":"TRK-10023","carrier":"BlueDart"}'
```

---

## 5. Interview Q&A Notes
1. **How does `Idempotency-Key` protect against both network retries and accidental client payload changes?**
   - Storing a SHA-256 hash (`request_hash`) alongside `(user_id, idempotency_key)` lets identical retries replay the stored `OrderResponse` cleanly with zero downstream calls, while reusing the same key with a modified cart/payment method fails loudly with `409 Conflict`.
2. **Why create one Parent Order plus `N` Seller Sub-Orders in a single ACID commit?**
   - Customers check out and pay once (single payment total), whereas independent vendors pack and ship items on different schedules; splitting in `V2__order_schema.sql` enforces atomic creation while isolating seller fulfillment status transitions.
