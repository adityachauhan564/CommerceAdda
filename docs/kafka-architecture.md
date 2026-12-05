# CommerceAdda — Kafka Event-Driven Architecture & Outbox (`Phase 9`)

**CommerceAdda** combines ACID local transactions with asynchronous Apache Kafka (`apache/kafka:3.9.0` KRaft) eventing using the **Transactional Outbox**, **Idempotent Consumers (`processed_events`)**, **Retry Backoff + Dead Letter Topics (`*.dlq`)**, and `orderId` partition ordering.

---

## 1. Domain Topics & Contracts (`contracts/common-events`)

All events travel wrapped in `EventEnvelope<T>` (`eventId`, `eventType`, `eventVersion`, `occurredAt`, `correlationId`, `payload`) defined in [EventEnvelope.java](file:///c:/Users/adity/Projects_Aditya_Nov_26/CommerceAdda/contracts/common-events/src/main/java/com/commerceadda/contracts/events/EventEnvelope.java) and [MarketplaceEvents.java](file:///c:/Users/adity/Projects_Aditya_Nov_26/CommerceAdda/contracts/common-events/src/main/java/com/commerceadda/contracts/events/MarketplaceEvents.java).

| Topic (`KafkaTopics`) | Partition Key | Producer | Consumers | DLQ |
| :--- | :--- | :--- | :--- | :--- |
| `commerceadda.order.created` | `orderId` | `order-service` | `inventory-service` | `commerceadda.order.created.dlq` |
| `commerceadda.inventory.reserved` | `orderId` | `inventory-service` | `order-service` | `commerceadda.inventory.reserved.dlq` |
| `commerceadda.inventory.rejected` | `orderId` | `inventory-service` | `order-service` | `commerceadda.inventory.rejected.dlq` |
| `commerceadda.inventory.release-requested` | `orderId` | `order-service` | `inventory-service` | `commerceadda.inventory.release-requested.dlq` |
| `commerceadda.payment.initiated` | `orderId` | `order-service` | `payment-service` | `commerceadda.payment.initiated.dlq` |
| `commerceadda.payment.succeeded` | `orderId` | `payment-service` | `order-service` (and `notification-service` in Phase 10) | `commerceadda.payment.succeeded.dlq` |
| `commerceadda.payment.failed` | `orderId` | `payment-service` | `order-service` (and `notification-service` in Phase 10) | `commerceadda.payment.failed.dlq` |
| `commerceadda.payment.refunded` | `orderId` | `payment-service` | Reporting / Ops | `commerceadda.payment.refunded.dlq` |
| `commerceadda.order.confirmed` | `orderId` | `order-service` | `cart-service` (and `notification-service` in Phase 10) | `commerceadda.order.confirmed.dlq` |
| `commerceadda.order.cancelled` | `orderId` | `order-service` | `notification-service` (Phase 10) | `commerceadda.order.cancelled.dlq` |

> **Why Partition Key = `orderId`?** Every event belonging to a checkout flow (`order.created -> inventory.reserved -> payment.initiated -> payment.succeeded -> order.confirmed`) hashes onto the **same Kafka partition**, preserving per-order FIFO ordering while scaling linearly across partitions for independent orders.

---

## 2. Transactional Outbox Relay (`FOR UPDATE SKIP LOCKED`)

```text
Business TX (ACID): INSERT/UPDATE entity + INSERT outbox_events (status='PENDING')
   └──> OutboxRelayScheduler:
          SELECT * FROM outbox_events
          WHERE status = 'PENDING' AND (next_attempt_at IS NULL OR next_attempt_at <= NOW())
          ORDER BY created_at ASC LIMIT :batchSize
          FOR UPDATE SKIP LOCKED
             ├─> Kafka send(topic, key=orderId, EventEnvelope(eventId=outbox.id)) + ack
             └─> UPDATE outbox_events SET status='PUBLISHED', published_at=NOW()
```

- **Crash Recovery:** Because `EventEnvelope.eventId` is deterministically set to `outbox_events.id`, crashing *after* broker acknowledgment and *before* committing `status='PUBLISHED'` replays the same `eventId`, which downstream consumers ignore safely via `processed_events`.
- **Multi-Replica Concurrency:** `FOR UPDATE SKIP LOCKED` prevents multiple instances of a service from picking up and publishing the same pending outbox batch simultaneously.
- **Kafka Flag:** `app.kafka.enabled` (`KAFKA_ENABLED`) toggles relays and listeners (`true` in `local` profile and Kafka integration tests; `false` in standalone unit/DB-only slices).

---

## 3. Idempotent Consumers, Retries & Dead Letter Queues

1. **Atomic Deduplication (`processed_events`):** Each service DB contains `processed_events(event_id PRIMARY KEY, event_type, consumer_group, processed_at)`. Consumers execute `INSERT INTO processed_events ... ON CONFLICT (event_id) DO NOTHING` inside the same database transaction as the state transition (or commit after idempotent service calls), incrementing `commerceadda.kafka.duplicate.total` when `0` rows are inserted.
2. **Exponential Backoff & Poison Pills:** Spring Kafka `DefaultErrorHandler` + `ExponentialBackOffWithMaxRetries` retries transient broker/DB errors up to `app.kafka.retry-max-attempts` times. Non-retryable `IllegalArgumentException` (malformed JSON / missing envelope fields) skips retries cleanly and routes immediately to `<topic>.dlq` via `DeadLetterPublishingRecoverer`.
3. **Prometheus Metrics:**
   - `commerceadda.outbox.pending.count` (Gauge per service)
   - `commerceadda.outbox.published.total` & `commerceadda.outbox.failed.total`
   - `commerceadda.kafka.consumed.total`, `commerceadda.kafka.duplicate.total`, `commerceadda.kafka.dlq.total`
