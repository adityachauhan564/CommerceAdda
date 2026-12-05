# CommerceAdda — Order Service API Contract (`v1`)

- **Gateway Base URL (Local):** `http://localhost:8080`
- **Direct Service URL (Local):** `http://localhost:8085`
- **Live OpenAPI JSON:** `GET http://localhost:8085/v3/api-docs` (`GET http://localhost:8080/v3/api-docs/order`)
- **Error Format:** RFC 7807 `application/problem+json` (`type`, `title`, `status`, `detail`, `instance`, `correlationId`, `timestamp`) + `X-Correlation-Id` response header.

---

## 1. Customer Order & Checkout Endpoints (`/api/v1/orders`)

Requires `ROLE_CUSTOMER`. Ownership (`order.userId == user.userId`) is verified on all single-order calls.

| Method & Path | Headers / Params | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/orders` | Required: `Idempotency-Key` | Execute idempotent checkout (`shippingAddressId` or inline `shippingAddress`, explicit `items` or current cart, `paymentMethod`), run Saga, return `OrderResponse` (`CONFIRMED`, `PAYMENT_UNKNOWN`, or `CANCELLED`) | `201`, `400`, `401`, `403`, `404`, `409`, `503` |
| `GET /api/v1/orders?status=&page=0&size=20` | — | Paginated orders belonging to authenticated customer | `200`, `401`, `403` |
| `GET /api/v1/orders/{orderId}` | — | Full Parent Order detail with `sellerSubOrders`, itemized snapshots, `statusHistory`, and `saga` state | `200`, `401`, `403`, `404` |
| `POST /api/v1/orders/{orderId}/cancel` | Optional `{ "reason": "..." }` | Cancel pre-confirmation customer order & release reserved inventory (`409` if `PAYMENT_UNKNOWN` or already `CONFIRMED`) | `200`, `401`, `403`, `404`, `409` |

---

## 2. Seller Sub-Order Fulfillment Endpoints (`/api/v1/seller/orders`)

Requires `ROLE_SELLER` with non-null `sellerId` claim and ownership (`subOrder.sellerId == user.sellerId`).

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/seller/orders?status=&page=0&size=20` | List authenticated seller's own `SellerSubOrderResponse` entries with items | `200`, `401`, `403` |
| `GET /api/v1/seller/orders/{subOrderId}` | View owned sub-order detail (`403` if another seller) | `200`, `401`, `403`, `404` |
| `PATCH /api/v1/seller/orders/{subOrderId}/status` | Advance confirmed sub-order fulfillment: `CONFIRMED -> PACKING -> SHIPPED -> DELIVERED` (optional `trackingNumber`, `carrier`) | `200`, `400`, `401`, `403`, `404`, `409` |

---

## 3. Admin & Operations Order Monitoring (`/api/v1/admin/orders`)

Requires `ROLE_ADMIN` or `ROLE_OPERATIONS`.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/admin/orders?status=&page=0&size=20` | Monitor platform orders (filterable by `PAYMENT_UNKNOWN`, `COMPENSATING`, etc.) | `200`, `401`, `403` |
| `GET /api/v1/admin/orders/{orderId}` | View complete order, sub-order, history, and Saga recovery state | `200`, `401`, `403`, `404` |
| `POST /api/v1/admin/orders/{orderId}/reconcile` | Trigger manual Saga reconciliation / compensation recovery for stuck or `PAYMENT_UNKNOWN` orders | `200`, `401`, `403`, `404` |

---

## 4. Downstream Payment Client Contract (Consumed by `order-service`, Implemented by `payment-service` in Track 8)

- `POST /api/v1/payments/intents` (Internal `SYSTEM` JWT + `Idempotency-Key: <orderId>`) -> returns `{ paymentId, orderId, status: SUCCEEDED|FAILED|UNKNOWN|PROCESSING, providerReference, failureReason }`.
- `GET /api/v1/payments/orders/{orderId}` (Internal `SYSTEM` JWT) -> reconciliation lookup returning current payment intent outcome.
