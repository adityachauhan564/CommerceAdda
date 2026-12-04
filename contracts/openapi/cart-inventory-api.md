# CommerceAdda — Cart & Inventory API Contracts (`v1`)

- **Gateway Base URL (Local):** `http://localhost:8080`
- **Direct URLs (Local):** `cart-service` `http://localhost:8083`, `inventory-service` `http://localhost:8084`
- **Live OpenAPI JSON:**
  - `GET http://localhost:8083/v3/api-docs`
  - `GET http://localhost:8084/v3/api-docs`
- **Error Format:** RFC 7807 `application/problem+json` (`type`, `title`, `status`, `detail`, `instance`, `correlationId`, `timestamp`) + `X-Correlation-Id` response header.

---

## 1. Cart Service Endpoints (`/api/v1/cart`)

Requires `ROLE_CUSTOMER`. Cart ownership is derived solely from the verified JWT `sub` (`userId`) claim.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/cart` | Get customer cart enriched live from Catalog & Inventory, grouped by `sellerGroups` | `200`, `401`, `403`, `503` |
| `POST /api/v1/cart/items` | Add item (or increment existing quantity up to `99`) after checking active catalog status and available stock | `200`, `400`, `401`, `403`, `404`, `409`, `503` |
| `PUT /api/v1/cart/items/{productId}` | Set exact line quantity (`1..99`) after validating product status and stock | `200`, `400`, `401`, `403`, `404`, `409`, `503` |
| `DELETE /api/v1/cart/items/{productId}` | Remove single product from cart and return updated cart | `200`, `401`, `403`, `404`, `503` |
| `DELETE /api/v1/cart` | Clear all items in customer cart | `204`, `401`, `403` |
| `POST /api/v1/cart/validate` | Re-validate all cart items against live Catalog & Inventory (`EMPTY_CART`, `PRODUCT_UNAVAILABLE`, `INSUFFICIENT_STOCK`) | `200`, `401`, `403`, `503` |

---

## 2. Inventory Service Endpoints

### 2.1 Public Storefront Availability Reads
| Method & Path | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `GET /api/v1/inventory/products/{productId}` | Public | Current `availableQty`, `reservedQty`, `sku`, and `inStock` flag | `200`, `404` |
| `GET /api/v1/inventory/availability?productIds=uuid1,uuid2` | Public | Batch stock lookup for product listings & `cart-service` | `200`, `400` |

### 2.2 Seller Stock Management (`/api/v1/seller/inventory`)
Requires `ROLE_SELLER` with non-null `sellerId` claim and ownership (`item.sellerId == user.sellerId`).

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/seller/inventory?page=0&size=20` | Paginated inventory items owned by authenticated seller | `200`, `401`, `403` |
| `PUT /api/v1/seller/inventory/{productId}` | Initialize inventory SKU and opening `initialAvailableQty` | `201`, `400`, `401`, `403`, `409` |
| `PATCH /api/v1/seller/inventory/{productId}/stock` | Adjust `availableQty` by non-zero `delta` with audit `reason` (prevents negative stock) | `200`, `400`, `401`, `403`, `404`, `409` |
| `GET /api/v1/seller/inventory/{productId}/movements` | Paginated `stock_movements` audit ledger for owned product | `200`, `401`, `403`, `404` |

### 2.3 Order Reservation Lifecycle (`/api/v1/inventory/reservations`)
Requires `ROLE_ADMIN`, `ROLE_OPERATIONS`, or `ROLE_SYSTEM`.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `POST /api/v1/inventory/reservations` | Atomically reserve all order line items in deterministic `productId` order (`RESERVED`); idempotent per `orderId` | `200`, `400`, `401`, `403`, `404`, `409` |
| `POST /api/v1/inventory/reservations/{orderId}/confirm` | Transition `RESERVED` -> `CONFIRMED` and deduct `reservedQty`; idempotent if already confirmed | `200`, `401`, `403`, `404`, `409` |
| `POST /api/v1/inventory/reservations/{orderId}/release` | Transition `RESERVED` -> `RELEASED` with optional `reason` and restore `availableQty`; rejected after confirm | `200`, `401`, `403`, `404`, `409` |
