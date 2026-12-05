# CommerceAdda — Notification Service (`Phase 10`)

`notification-service` (`port 8087`, `notification_db`) is an independent, asynchronously decoupled microservice responsible for **in-app alerts**, **email delivery**, **user notification preferences**, and **delivery audit history** (`FR-10`, `NFR-04`).

---

## 1. Asynchronous Isolation & Failure Semantics

- **Consumed Kafka Topics (`group-id: notification-service`):**
  - `commerceadda.order.confirmed` (`OrderConfirmedPayload`)
  - `commerceadda.order.cancelled` (`OrderCancelledPayload`)
  - `commerceadda.payment.succeeded` (`PaymentSucceededPayload`)
  - `commerceadda.payment.failed` (`PaymentFailedPayload`)
  - `commerceadda.payment.refunded` (`PaymentRefundedPayload`)
  - `commerceadda.notification.requested` (`NotificationRequestedPayload`)
- **Zero Back-Propagation (`NFR-04`):** `notification-service` produces **zero** domain events back to `order-service` or `payment-service`. If an external SMTP / email provider fails, `order-service` orders remain `CONFIRMED`.
- **Two-Stage Persistence + Partial Failure Safety:**
  1. In-app notification (`IN_APP`) and initial `EMAIL (PENDING)` rows are persisted idempotently using `(event_id, channel)` uniqueness (`uk_notifications_event_channel`) inside a `TransactionTemplate`.
  2. Email delivery runs through the pluggable [`EmailSender`](../services/notification-service/src/main/java/com/commerceadda/notification/service/EmailSender.java) interface (`LoggingSimulatedEmailSender` locally).
  3. On SMTP failure, the `EMAIL` row is marked `FAILED` (without rolling back or duplicating the `IN_APP` row), `DefaultErrorHandler` retries with exponential backoff, and exhausted/malformed records route cleanly to `<topic>.dlq` via `DeadLetterPublishingRecoverer`.
  4. Once delivery completes, `processed_events(event_id PK)` (`ON CONFLICT (event_id) DO NOTHING`) ensures redeliveries are no-ops.

---

## 2. User Preferences & History APIs

- Customers/sellers view paginated `IN_APP` notifications (`GET /api/v1/notifications`), query `unreadCount`, mark items read (`PATCH /api/v1/notifications/{id}/read`, IDOR-protected), mark all read (`PATCH /api/v1/notifications/read-all`), and configure `inAppEnabled`, `emailEnabled`, category toggles (`orderUpdatesEnabled`, `paymentUpdatesEnabled`, `marketingEnabled`), and `overrideEmail`.
- Admins/operations query cross-channel delivery history (`GET /api/v1/admin/notifications`) and dispatch manual alerts (`POST /api/v1/admin/notifications/send`).

---

## 3. Prometheus Metrics

- `commerceadda.kafka.consumed.total` (`service=notification-service`)
- `commerceadda.kafka.duplicate.total` (`service=notification-service`)
- `commerceadda.kafka.dlq.total` (`service=notification-service`)
- `commerceadda.notification.sent.total` (`channel=IN_APP|EMAIL`)
- `commerceadda.notification.failed.total` (`channel=EMAIL`)
