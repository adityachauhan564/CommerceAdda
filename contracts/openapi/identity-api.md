# CommerceAdda — Identity Service & API Gateway API Contract (`v1`)

- **Gateway Base URL (Local):** `http://localhost:8080`
- **Identity Service Direct URL (Local):** `http://localhost:8081`
- **Live OpenAPI JSON:**
  - `GET http://localhost:8081/v3/api-docs`
  - `GET http://localhost:8080/v3/api-docs/identity` (via API Gateway)
  - `GET http://localhost:8080/swagger-ui.html` (aggregated Swagger UI)
- **Standard Headers:**
  - `X-Correlation-Id`: Optional on request (auto-generated UUID if absent); always echoed in responses.
  - `Authorization: Bearer <accessToken>`: Required for protected routes.
- **Standard Error Format (`application/problem+json` — RFC 7807):**
  ```json
  {
    "type": "https://commerceadda.dev/problems/unauthorized",
    "title": "Unauthorized",
    "status": 401,
    "detail": "Valid Bearer authentication token is required",
    "instance": "/api/v1/users/me",
    "correlationId": "a7f2b4c1-...",
    "timestamp": "2026-12-04T17:20:00Z"
  }
  ```

---

## 1. Authentication Endpoints (`/api/v1/auth`)

| Method & Path | Auth | Rate Limit (Gateway) | Description | Status Codes |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/auth/register` | Public | 5 req/s, burst 10 | Register customer (`CUSTOMER` role), sets `commerceadda_refresh` HttpOnly cookie | `201`, `400`, `409`, `429` |
| `POST /api/v1/auth/login` | Public | 5 req/s, burst 10 | Verify email + BCrypt password, issue JWT + refresh cookie | `200`, `400`, `401`, `403`, `429` |
| `POST /api/v1/auth/refresh` | Refresh Cookie | 5 req/s, burst 10 | Rotate refresh token within family; reuse triggers full family revocation | `200`, `401`, `403`, `429` |
| `POST /api/v1/auth/logout` | Refresh Cookie | 5 req/s, burst 10 | Revoke active refresh token family and expire cookie (`Max-Age=0`) | `204` |

### `POST /api/v1/auth/register`
Request:
```json
{
  "email": "alice@commerceadda.dev",
  "password": "StrongPassword1!",
  "fullName": "Alice Buyer",
  "phone": "+919876543210"
}
```
Response (`201 Created`, plus `Set-Cookie: commerceadda_refresh=...; HttpOnly; SameSite=Lax; Path=/api/v1/auth`):
```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "user": {
    "id": "uuid",
    "email": "alice@commerceadda.dev",
    "fullName": "Alice Buyer",
    "phone": "+919876543210",
    "roles": ["CUSTOMER"],
    "sellerId": null
  }
}
```

---

## 2. User Profile & Addresses (`/api/v1/users/me`)

| Method & Path | Auth | IDOR Protection | Description | Status Codes |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/users/me` | Authenticated | Scoped to JWT `sub` | Get caller's profile & roles | `200`, `401` |
| `PUT /api/v1/users/me` | Authenticated | Scoped to JWT `sub` | Update `fullName` and `phone` | `200`, `400`, `401` |
| `GET /api/v1/users/me/addresses` | Authenticated | Scoped to `userId` | List saved addresses (default first) | `200`, `401` |
| `POST /api/v1/users/me/addresses` | Authenticated | Scoped to `userId` | Create address (clears prior default if `isDefault=true`) | `201`, `400`, `401` |
| `PUT /api/v1/users/me/addresses/{addressId}` | Authenticated | `findByIdAndUserId` | Update caller's address | `200`, `400`, `401`, `404` |
| `DELETE /api/v1/users/me/addresses/{addressId}` | Authenticated | `findByIdAndUserId` | Delete caller's address | `204`, `401`, `404` |

---

## 3. Seller Onboarding & Ownership (`/api/v1/sellers`)

| Method & Path | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/sellers/register` | Authenticated | Submit seller application (`PENDING_APPROVAL`, unique `storeSlug` `^[a-z0-9-]+$`) | `201`, `400`, `401`, `409` |
| `GET /api/v1/sellers/me` | Authenticated | View caller's seller application/store profile | `200`, `401`, `404` |
| `GET /api/v1/sellers/{sellerId}/ownership-check` | Authenticated | Verify caller owns `sellerId` AND status is `APPROVED` | `200`, `401`, `403`, `404` |

---

## 4. Admin & Operations Endpoints (`/api/v1/admin`)

| Method & Path | Role Required | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `GET /api/v1/admin/sellers?status=PENDING_APPROVAL&page=0&size=20` | `ADMIN` or `OPERATIONS` | Paginated seller queue filtered by optional `SellerStatus` | `200`, `401`, `403` |
| `PATCH /api/v1/admin/sellers/{sellerId}/status` | `ADMIN` or `OPERATIONS` | Approve (`APPROVED`), reject (`REJECTED`), or suspend (`SUSPENDED`) seller; updates `SELLER` role and revokes active refresh tokens | `200`, `400`, `401`, `403`, `404` |
| `GET /api/v1/admin/users?page=0&size=20` | `ADMIN` | Paginated list of platform users | `200`, `401`, `403` |
| `PUT /api/v1/admin/users/{userId}/roles` | `ADMIN` | Replace user roles (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`) and revoke active refresh tokens | `200`, `400`, `401`, `403`, `404` |
