# CommerceAdda — Catalog Service API Contract (`v1`)

- **Gateway Base URL (Local):** `http://localhost:8080`
- **Direct Service URL (Local):** `http://localhost:8082`
- **Live OpenAPI JSON:**
  - `GET http://localhost:8082/v3/api-docs`
  - `GET http://localhost:8080/v3/api-docs/catalog` (via API Gateway)
- **Error Format:** RFC 7807 `application/problem+json` (`type`, `title`, `status`, `detail`, `instance`, `correlationId`, `timestamp`) + `X-Correlation-Id` response header.

---

## 1. Public Storefront & Internal Lookup Endpoints

| Method & Path | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `GET /api/v1/products` | Public | Paginated active products. Filters: `q`, `category` (slug), `categoryId`, `sellerId`, `brand`, `minPrice`, `maxPrice`, `page`, `size` (max 100), `sort` (`createdAt`, `price`, `title`, `updatedAt`) | `200`, `400` |
| `GET /api/v1/products/{productId}` | Public | Get active product detail by UUID (`404` if inactive or missing) | `200`, `404` |
| `GET /api/v1/products/slug/{slug}` | Public | Get active product detail by slug | `200`, `404` |
| `GET /api/v1/products/batch?ids=uuid1,uuid2` | Public | Batch lookup of active products by UUIDs (used by `cart-service` / `order-service`) | `200`, `400` |
| `GET /api/v1/categories` | Public | List active categories ordered by name | `200` |
| `GET /api/v1/categories/{slug}` | Public | Get active category by slug | `200`, `404` |

---

## 2. Seller Product Management Endpoints (`/api/v1/seller/products`)

Requires `ROLE_SELLER` with a non-null `sellerId` claim in the JWT. Ownership (`product.sellerId == user.sellerId`) is verified on every single-product endpoint.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/seller/products?active=&q=&page=0&size=20` | List authenticated seller's own products (including inactive) | `200`, `401`, `403` |
| `GET /api/v1/seller/products/{productId}` | Fetch single owned product | `200`, `401`, `403`, `404` |
| `POST /api/v1/seller/products` | Create product with categories, images, and attributes | `201`, `400`, `401`, `403`, `409` |
| `PUT /api/v1/seller/products/{productId}` | Update product details, categories, images, and attributes | `200`, `400`, `401`, `403`, `404`, `409` |
| `PATCH /api/v1/seller/products/{productId}/activate` | Activate owned product (`active=true`) | `200`, `401`, `403`, `404` |
| `PATCH /api/v1/seller/products/{productId}/deactivate` | Deactivate owned product (`active=false`) | `200`, `401`, `403`, `404` |
| `POST /api/v1/seller/products/{productId}/images` | Append image to owned product (clears previous primary if `primary=true`) | `201`, `400`, `401`, `403`, `404` |
| `DELETE /api/v1/seller/products/{productId}/images/{imageId}` | Remove image from owned product | `200`, `401`, `403`, `404` |
| `PUT /api/v1/seller/products/{productId}/attributes` | Replace/sync attributes on owned product | `200`, `400`, `401`, `403`, `404` |

---

## 3. Admin & Operations Catalog Endpoints

Requires `ROLE_ADMIN` or `ROLE_OPERATIONS`.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/admin/products?active=&sellerId=&q=` | Paginated cross-seller product oversight | `200`, `401`, `403` |
| `PATCH /api/v1/admin/products/{productId}/status` | Activate or deactivate any product (`{"active": true\|false}`) | `200`, `400`, `401`, `403`, `404` |
| `GET /api/v1/admin/categories` | List all categories (including inactive) | `200`, `401`, `403` |
| `POST /api/v1/categories` | Create a category | `201`, `400`, `401`, `403`, `409` |
| `PUT /api/v1/categories/{categoryId}` | Update a category | `200`, `400`, `401`, `403`, `404`, `409` |
| `DELETE /api/v1/categories/{categoryId}` | Delete a category | `204`, `401`, `403`, `404` |
