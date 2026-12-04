# 06 — Architecture Decision Records (ADRs)

## ADR-001: Event-Driven Microservices (8 Services) over Modular Monolith
- **Context:** CommerceAdda aims to demonstrate distributed systems, Kafka, Saga, Outbox, and fault isolation.
- **Decision:** Deploy 8 independently buildable services (`api-gateway`, `identity-service`, `catalog-service`, `inventory-service`, `cart-service`, `order-service`, `payment-service`, `notification-service`).
- **Consequences:** Enables independent scaling and fault isolation; requires Saga, Outbox, and OpenTelemetry to manage eventual consistency and distributed debugging.

## ADR-002: Separate `inventory-service` from `catalog-service`
- **Context:** Catalog is read-heavy and cacheable; Inventory requires high-contention atomic stock reservations.
- **Decision:** Keep `catalog-service` and `inventory-service` in separate services and databases.
- **Consequences:** Stock updates never contend with product metadata queries; requires cross-service validation at cart/checkout.

## ADR-003: Orchestrated Saga over Choreography
- **Context:** Multi-step checkout (Inventory → Payment → Confirm/Compensate) has complex failure paths including `UNKNOWN` payment timeouts.
- **Decision:** Use an explicit Saga orchestrator in `order-service` backed by `saga_instances`.
- **Consequences:** Centralized visibility of order state transitions and clear compensation logic; `order-service` owns workflow coordination.

## ADR-004: Transactional Outbox for Kafka Publishing
- **Context:** Direct `db.save()` + `kafka.send()` risks dual-write inconsistency if the process crashes between them.
- **Decision:** Persist domain events to `outbox_events` in the same ACID transaction as the entity, then relay asynchronously to Kafka.
- **Consequences:** Guarantees at-least-once event publishing; requires idempotent consumers downstream.

## ADR-005: Conditional SQL + Optimistic Locking for Inventory Concurrency
- **Context:** Concurrent checkouts for the last unit of a SKU can cause overselling under naive read-modify-write.
- **Decision:** Use `UPDATE inventory_items SET available_qty = available_qty - :qty, reserved_qty = reserved_qty + :qty WHERE sku_id = :skuId AND available_qty >= :qty` paired with `@Version` and DB `CHECK (available_qty >= 0)`.
- **Consequences:** Zero negative stock without heavy distributed locks.

## ADR-006: Typed JSON with `eventVersion` over Avro/Schema Registry
- **Context:** Local and CI environments should remain lean without extra Schema Registry infrastructure.
- **Decision:** Share versioned Java record contracts in `contracts/common-events` serialized as JSON with an explicit `eventVersion` field.
- **Consequences:** Human-readable in Kafka UI and simple to evolve; requires disciplined backward-compatible JSON changes.

## ADR-007: Parent Order + Seller Sub-Orders for Multi-Vendor Checkout
- **Context:** Customers buy from multiple sellers in one cart.
- **Decision:** Create one Parent Order (payment & customer total) and N Seller Sub-Orders (per-seller fulfillment).
- **Consequences:** Clean customer checkout UX with independent seller fulfillment tracking.

## ADR-008: Vite + React + TypeScript (`pnpm`) for `frontend/`
- **Context:** CommerceAdda is an authenticated, multi-portal marketplace backed by `api-gateway`.
- **Decision:** Use Vite + React + TypeScript + Tailwind CSS + `shadcn/ui` + React Router + TanStack Query + `pnpm`.
- **Consequences:** Fast local HMR, clean SPA deployment to S3 + CloudFront, and strict type safety.
