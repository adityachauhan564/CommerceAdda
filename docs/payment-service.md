# CommerceAdda — Payment Service (`Phase 8`)

The **Payment Service (`:8086`, `payment_db`)** isolates financial state, external/simulated provider latency, idempotent payment execution, HMAC-SHA256 signed webhooks, refunds, and `UNKNOWN` payment reconciliation from `order-service` and `catalog-service`.

---

## 1. Schema & Lifecycle (`V2__payment_schema.sql`)

| Table | Purpose |
| :--- | :--- |
| `payments` | One payment ledger per `order_id` with `idempotency_key`, SHA-256 `request_hash`, `@Version`, `provider_reference`, refund fields, and reconciliation backoff timestamps. |
| `payment_attempts` | Ordered ledger of `CHARGE`, `RECONCILE`, `REFUND`, and `WEBHOOK_UPDATE` calls against the provider. |
| `webhook_events` | Stores raw incoming webhook payloads keyed uniquely by `provider_event_id` to prevent duplicate delivery side effects. |
| `outbox_events` | ACID-persisted domain events (`payment.succeeded`, `payment.failed`, `payment.refunded`) ready for Track 9 Kafka relay. |

### Payment State Machine
```text
CREATED -> PROCESSING
  ├─> SUCCEEDED ──(refund)──> REFUNDED
  ├─> FAILED
  └─> UNKNOWN ──(reconcile / signed webhook)──> SUCCEEDED | FAILED
```

---

## 2. Idempotency, Webhooks & Reconciliation

1. **`Idempotency-Key` + `request_hash`:** Every `POST /api/v1/payments/intents` requires `Idempotency-Key`. Identical retries replay the persisted `PaymentResponse` cleanly without calling the provider again; reusing the key with an altered amount or order fails with `409 Conflict`.
2. **HMAC-SHA256 Webhook Verification (`X-Webhook-Signature`):** `POST /api/v1/webhooks/payments` hashes the **exact raw request string** using `app.payment.webhook-secret` and constant-time `MessageDigest.isEqual` (supporting optional `sha256=` prefix). Invalid signatures fail with `401 Unauthorized`; duplicate `providerEventId` payloads return `IGNORED_DUPLICATE` cleanly; conflicting transitions after terminal capture return `409 Conflict`.
3. **Simulated Provider Directives (`SimulatedPaymentProvider`):** Supports `SUCCEEDED` (default), `FAILED`, `UNKNOWN` / `TIMEOUT`, `UNKNOWN_THEN_SUCCEED`, and `UNKNOWN_THEN_FAIL` for testing both timeout deferral (`202 Accepted`) and `PaymentReconciliationScheduler` recovery.

---

## 3. Sample Usage

### Create Payment Intent
```bash
curl -X POST http://localhost:8086/api/v1/payments/intents \
  -H "Authorization: Bearer <SYSTEM_JWT>" \
  -H "Idempotency-Key: <ORDER_UUID>" \
  -H "Content-Type: application/json" \
  -d '{"orderId":"<ORDER_UUID>","userId":"<USER_UUID>","amount":1499.00,"currency":"INR","paymentMethod":"CARD"}'
```

### Send Signed Provider Webhook
```bash
# Signature = HMAC_SHA256(webhookSecret, rawBody)
curl -X POST http://localhost:8080/api/v1/webhooks/payments \
  -H "X-Webhook-Signature: sha256=<HEX_HMAC>" \
  -H "Content-Type: application/json" \
  -d '{"providerEventId":"evt_101","eventType":"payment.succeeded","orderId":"<ORDER_UUID>"}'
```
