# CommerceAdda — Notification Service API Contract (`v1`)

- **Gateway Base URL (Local):** `http://localhost:8080`
- **Direct Service URL (Local):** `http://localhost:8087`
- **Live OpenAPI JSON:** `GET http://localhost:8087/v3/api-docs` (`GET http://localhost:8080/v3/api-docs/notification`)
- **Error Format:** RFC 7807 `application/problem+json` (`type`, `title`, `status`, `detail`, `instance`, `correlationId`, `timestamp`) + `X-Correlation-Id` response header.

---

## 1. User Notification & Preference Endpoints (`/api/v1/notifications`)

Requires authenticated JWT with role `CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`, or `SYSTEM`.

| Method & Path | Description | Status Codes |
| :--- | :--- | :--- |
| `GET /api/v1/notifications?unreadOnly=false&page=0&size=20` | Paginated `IN_APP` notifications (`SENT`) for the authenticated user. | `200`, `401` |
| `GET /api/v1/notifications/unread-count` | Returns `{ "unreadCount": <long> }` for the authenticated user. | `200`, `401` |
| `PATCH /api/v1/notifications/{notificationId}/read` | Mark a notification read (IDOR-checked: owner or staff only). | `200`, `401`, `403`, `404` |
| `PATCH /api/v1/notifications/read-all` | Mark all unread `IN_APP` notifications read for the authenticated user. | `200`, `401` |
| `GET /api/v1/notifications/preferences` | Fetch channel & category preferences for the authenticated user. | `200`, `401` |
| `PUT /api/v1/notifications/preferences` | Update `inAppEnabled`, `emailEnabled`, `orderUpdatesEnabled`, `paymentUpdatesEnabled`, `marketingEnabled`, and `overrideEmail`. | `200`, `400`, `401` |

---

## 2. Admin & System Endpoints (`/api/v1/admin/notifications`)

| Method & Path | Auth | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `GET /api/v1/admin/notifications?userId=&channel=&status=&page=0&size=20` | `ADMIN`, `OPERATIONS` | Paginated cross-channel delivery audit log (`IN_APP`/`EMAIL`, `SENT`/`FAILED`/`SKIPPED`). | `200`, `401`, `403` |
| `POST /api/v1/admin/notifications/send` | `ADMIN`, `OPERATIONS`, `SYSTEM` | Manually dispatch a notification respecting target user preferences. | `202`, `400`, `401`, `403` |
