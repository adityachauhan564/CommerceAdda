# CommerceAdda — Payment Service API Contract (`v1`)

- **Gateway Base URL (Local):** `http://localhost:8080`
- **Direct Service URL (Local):** `http://localhost:8086`
- **Live OpenAPI JSON:** `GET http://localhost:8086/v3/api-docs` (`GET http://localhost:8080/v3/api-docs/payment`)
- **Error Format:** RFC 7807 `application/problem+json` (`type`, `title`, `status`, `detail`, `instance`, `correlationId`, `timestamp`) + `X-Correlation-Id` response header.

---

## 1. Payment Endpoints (`/api/v1/payments`)

| Method & Path | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/payments/intents` | `SYSTEM`, `ADMIN`, `OPERATIONS`, or owning `CUSTOMER` | Required `Idempotency-Key`. Create/charge payment (`202` when `UNKNOWN`, `200` when `SUCCEEDED` or `FAILED`). | `200`, `202`, `400`, `401`, `403`, `409` |
| `GET /api/v1/payments/orders/{orderId}` | `SYSTEM`, `ADMIN`, `OPERATIONS`, or owning `CUSTOMER` | Lookup payment status and attempts by `orderId` (IDOR-checked for `CUSTOMER`). | `200`, `401`, `403`, `404` |
| `POST /api/v1/payments/{paymentId}/refund` | `SYSTEM`, `ADMIN`, `OPERATIONS` | Refund a `SUCCEEDED` payment (`SUCCEEDED -> REFUNDED`) and append `payment.refunded` outbox event. | `200`, `401`, `403`, `404`, `409` |

---

## 2. Webhook Endpoint (`/api/v1/webhooks/payments`)

| Method & Path | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/webhooks/payments` | HMAC-SHA256 `X-Webhook-Signature` (`sha256=<hex>` or `<hex>`) | Apply `payment.succeeded`, `payment.failed`, or `payment.refunded` idempotently by `providerEventId`. | `200`, `400`, `401`, `404`, `409` |

---

## 3. Admin & Operations Payment Monitoring (`/api/v1/admin/payments`)

Requires `ROLE_ADMIN` or `ROLE_OPERATIONS`.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/admin/payments?status=&page=0&size=20` | Paginated platform payments (filterable by `UNKNOWN`, `FAILED`, `SUCCEEDED`, `REFUNDED`). | `200`, `401`, `403` |
| `GET /api/v1/admin/payments/{paymentId}` | View payment details and `attempts` history. | `200`, `401`, `403`, `404` |
| `POST /api/v1/admin/payments/{paymentId}/reconcile` | Reconcile an `UNKNOWN` payment via provider probe or explicit `resolvedOutcome` (`SUCCEEDED` / `FAILED`). | `200`, `400`, `401`, `403`, `404` |
