# Track 5 Specification: Phase 5 — Catalog Service

Implement `services/catalog-service` (`catalog_db`) for **CommerceAdda**:
- **Schema & Seed Data:** Flyway migrations for `categories`, `products`, `product_categories`, `product_images`, `product_attributes`, performance indexes, and deterministic seed catalog data.
- **Security & Seller Ownership:** Stateless HMAC-SHA JWT verification (`jjwt`), `X-Correlation-Id` propagation, RFC 7807 `ProblemDetail` errors, `SELLER` ownership checks (`product.sellerId == authenticatedUser.sellerId`), and `ADMIN`/`OPERATIONS` moderation & category management.
- **Public Discovery:** Browse, paginate, sort, filter (category, price range, brand, seller), and keyword search over active products (`GET /api/v1/products`, `GET /api/v1/products/{id}`, `GET /api/v1/products/slug/{slug}`, `GET /api/v1/products/batch`, `GET /api/v1/categories`).
- **Docs & Tests:** Unit tests, `@WebMvcTest` controller tests, Testcontainers PostgreSQL 16 integration tests, endpoint & architecture docs (`docs/catalog-service.md`, `contracts/openapi/catalog-api.md`).
