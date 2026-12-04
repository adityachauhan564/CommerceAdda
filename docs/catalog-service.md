# CommerceAdda — Catalog Service Architecture & Sample API Usage

This document covers the Phase 5 (Track 5) implementation of `services/catalog-service` (`catalog_db`).

---

## 1. Bounded Context & Schema (`catalog_db`)

`catalog-service` owns product metadata and category hierarchies independently from `inventory-service` (`inventory_db`). Separating product reads/search from high-contention stock mutations prevents inventory lock contention from slowing down storefront browsing.

| Table | Purpose | Key Constraints & Indexes |
| :--- | :--- | :--- |
| `categories` | Hierarchical category taxonomy (`parent_id` self-FK) | Unique `slug`; indexes on `parent_id`, `active` |
| `products` | Multi-seller products (`seller_id` logical ref to `identity_db`) | Unique `sku`, unique `slug`, `CHECK (price >= 0)`; indexes on `seller_id`, `(active, created_at DESC)`, `(active, price)`, `brand` |
| `product_categories` | Many-to-many product ↔ category mapping | Composite PK `(product_id, category_id)`; index on `category_id` |
| `product_images` | Ordered product gallery URLs + `is_primary` flag | FK cascade on `product_id`; index on `(product_id, display_order)` |
| `product_attributes` | Key/value specifications (`Battery Life`, `DPI`, etc.) | Unique `(product_id, attr_key)`; index on `product_id` |

Seed data in `V3__catalog_seed_data.sql` populates 4 categories and 4 active products across two sample sellers for immediate local browsing.

---

## 2. Key Engineering Decisions

- **Seller Ownership from Verified JWT (`AuthenticatedUser#sellerId`):**
  - `catalog-service` validates the incoming `Authorization: Bearer <jwt>` signature directly using `JwtService` and requires both `ROLE_SELLER` and a non-null `sellerId` claim (which `identity-service` includes only for `APPROVED` sellers).
  - Every seller read/update/activation/image/attribute mutation verifies `product.getSellerId().equals(user.sellerId())`, rejecting cross-seller attempts with `403 Forbidden`.
- **N+1 Prevention Without Pagination Breakage:**
  - Filtering/pagination runs via `JpaSpecificationExecutor<ProductEntity>` using `EXISTS` subqueries for category joins (preventing duplicate rows in `LIMIT/OFFSET` queries), combined with `@BatchSize(size = 50)` on `categories`, `images`, and `attributes`.
- **Sort Field Whitelisting:**
  - `ProductService.sanitizePageable` restricts sorting to `createdAt`, `price`, `title`, and `updatedAt` (returning `400 Bad Request` for unsupported fields).
- **In-Place Attribute Sync:**
  - Updating a product synchronizes `product_attributes` by `attrKey` in place so Hibernate avoids transient unique-constraint collisions on `(product_id, attr_key)`.

---

## 3. Sample API Test Examples (via `api-gateway` `:8080`)

### Browse, Filter, Sort & Search Active Products (Public)
```bash
curl -sS "http://localhost:8080/api/v1/products?q=keyboard&minPrice=4000&maxPrice=6000&sort=price,asc&page=0&size=20"
```

### Fetch Product by Slug or Batch IDs (Public)
```bash
curl -sS "http://localhost:8080/api/v1/products/slug/commerceadda-pro-anc-headphones"
curl -sS "http://localhost:8080/api/v1/products/batch?ids=33333333-3333-3333-3333-333333333001,33333333-3333-3333-3333-333333333002"
```

### Create a Product as an Approved `SELLER`
```bash
curl -sS -X POST "http://localhost:8080/api/v1/seller/products" \
  -H "Authorization: Bearer $SELLER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "sku": "CA-DESK-101",
    "title": "Ergonomic Aluminum Laptop Stand",
    "slug": "ergonomic-aluminum-laptop-stand",
    "description": "Foldable anodized aluminum stand supporting laptops up to 17 inches.",
    "price": 1899.00,
    "currency": "INR",
    "brand": "DeskCraft",
    "categoryIds": ["22222222-2222-2222-2222-222222222001"],
    "images": [
      {"url": "https://cdn.commerceadda.dev/products/laptop-stand.jpg", "altText": "Laptop stand", "displayOrder": 0, "primary": true}
    ],
    "attributes": [
      {"key": "Material", "value": "Anodized Aluminum"},
      {"key": "Max Load", "value": "5 kg"}
    ]
  }'
```

### Deactivate / Reactivate Own Product (`SELLER`) & Moderate (`ADMIN` / `OPERATIONS`)
```bash
curl -sS -X PATCH "http://localhost:8080/api/v1/seller/products/$PRODUCT_ID/deactivate" \
  -H "Authorization: Bearer $SELLER_TOKEN"

curl -sS -X PATCH "http://localhost:8080/api/v1/admin/products/$PRODUCT_ID/status" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"active": true}'
```
