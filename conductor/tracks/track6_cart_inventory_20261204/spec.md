# Track 6 Specification: Phase 6 — Cart & Inventory Services

Implement `services/inventory-service` (`inventory_db`), `services/cart-service` (`cart_db`), and public stock read access on `services/api-gateway` for **CommerceAdda**:
- **Inventory Service:** `inventory_items` (`available_qty`, `reserved_qty`, `@Version`, non-negative SQL `CHECK`), `inventory_reservations` (`(order_id, product_id)` idempotency), `stock_movements` audit ledger, conditional atomic SQL updates, confirm/release/expiry scheduler, seller stock management with ownership checks, and public stock availability reads.
- **Cart Service:** Persistent `carts` and `cart_items` per `CUSTOMER`, synchronous validation against `catalog-service` and `inventory-service` (`RestClient` with timeouts + `X-Correlation-Id`), live enriched cart response, and checkout readiness validation.
- **Tests & Docs:** Multi-threaded contention tests (last-item competition via Testcontainers PostgreSQL 16), sync client stub tests, concurrency/consistency documentation (`docs/cart-and-inventory.md`), and API contracts (`contracts/openapi/cart-inventory-api.md`).
