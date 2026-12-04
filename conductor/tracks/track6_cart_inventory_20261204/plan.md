# Track 6 Plan: Phase 6 — Cart & Inventory Services

- [x] Branch `feat/track-6-cart-inventory` from synced `main`
- [x] Implement `inventory-service` Flyway schema (`V2__inventory_schema.sql`, `V3__inventory_seed_data.sql`), entities, conditional atomic SQL updates, idempotent reservations, expiry scheduler, JWT RBAC, and REST controllers
- [x] Implement `cart-service` Flyway schema (`V2__cart_schema.sql`), entities, `CatalogClient`/`InventoryClient` with timeouts, JWT RBAC, and Cart REST controllers
- [x] Update `api-gateway` security to allow public `GET /api/v1/inventory/products/**` and `GET /api/v1/inventory/availability/**`
- [x] Add unit tests, multi-threaded Testcontainers concurrency tests, and cart integration tests
- [x] Write `docs/cart-and-inventory.md` and `contracts/openapi/cart-inventory-api.md`
- [x] Run `mvn -B clean test` for `inventory-service`, `cart-service`, and `api-gateway`, and verify zero `CommerceHub` occurrences
