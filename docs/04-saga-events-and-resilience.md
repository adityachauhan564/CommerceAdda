# 04 — Order/Payment Lifecycles, Saga Orchestration, Failures & Kafka Catalog

## 1. Order and Payment Lifecycle State Machines

### Order Lifecycle (`order-service`)

```mermaid
stateDiagram-v2
    [*] --> PENDING: Checkout submitted (Idempotency-Key)
    PENDING --> INVENTORY_RESERVED: inventory.reserved
    PENDING --> CANCELLED: inventory.rejected / timeout
    INVENTORY_RESERVED --> PAYMENT_PENDING: payment.initiated
    PAYMENT_PENDING --> CONFIRMED: payment.succeeded
    PAYMENT_PENDING --> PAYMENT_UNKNOWN: payment timeout / gateway 5xx
    PAYMENT_UNKNOWN --> CONFIRMED: reconciliation -> SUCCEEDED
    PAYMENT_UNKNOWN --> COMPENSATING: reconciliation -> FAILED
    PAYMENT_PENDING --> COMPENSATING: payment.failed
    COMPENSATING --> CANCELLED: inventory.release.requested published
    CONFIRMED --> [*]
    CANCELLED --> [*]
```

### Payment Lifecycle (`payment-service`)

```mermaid
stateDiagram-v2
    [*] --> CREATED: payment.initiated consumed
    CREATED --> PROCESSING: Provider charge called
    PROCESSING --> SUCCEEDED: Provider confirms / webhook
    PROCESSING --> FAILED: Card declined / hard error
    PROCESSING --> UNKNOWN: Provider timeout / network error
    UNKNOWN --> SUCCEEDED: Reconciliation confirms capture
    UNKNOWN --> FAILED: Reconciliation confirms failure
    SUCCEEDED --> REFUNDED: Refund requested & completed
```

---

## 2. Saga Orchestration Sequence Diagram

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant GW as api-gateway
    participant Ord as order-service (Saga)
    participant Outbox as Outbox Relay
    participant Kafka as Kafka (KRaft)
    participant Inv as inventory-service
    participant Pay as payment-service
    participant Notif as notification-service

    Customer->>GW: POST /api/v1/orders (Idempotency-Key)
    GW->>Ord: Forward request + X-User-Id + X-Correlation-Id
    Ord->>Ord: Save Order(PENDING) + SagaInstance + Outbox(order.created)
    Ord-->>Customer: 202 Accepted (orderId, PENDING)

    Outbox->>Kafka: Publish commerceadda.order.created (key=orderId)
    Kafka->>Inv: Consume order.created
    Inv->>Inv: Conditional SQL reserve (available >= qty) + Outbox
    Inv->>Kafka: Publish commerceadda.inventory.reserved

    Kafka->>Ord: Consume inventory.reserved
    Ord->>Ord: Update Saga(PAYMENT_PENDING) + Outbox(payment.initiated)
    Ord->>Kafka: Publish commerceadda.payment.initiated

    Kafka->>Pay: Consume payment.initiated
    alt Payment Succeeds
        Pay->>Kafka: Publish commerceadda.payment.succeeded
        Kafka->>Ord: Consume payment.succeeded
        Ord->>Ord: Update Order(CONFIRMED) + Outbox(order.confirmed)
        Ord->>Kafka: Publish commerceadda.order.confirmed
        Kafka->>Notif: Send confirmation email & in-app alert
    else Payment Declined / Confirmed Failure
        Pay->>Kafka: Publish commerceadda.payment.failed
        Kafka->>Ord: Consume payment.failed
        Ord->>Ord: Update Order(COMPENSATING -> CANCELLED)
        Ord->>Kafka: Publish commerceadda.inventory.release.requested
        Kafka->>Inv: Release reserved stock back to available
        Ord->>Kafka: Publish commerceadda.order.cancelled
        Kafka->>Notif: Send cancellation notification
    end
```

---

## 3. Failure and Recovery Scenarios

| Failure Scenario | Root Risk | CommerceAdda Mitigation |
| :--- | :--- | :--- |
| **DB commits order, process crashes before Kafka publish** | Dual-write loss (order stuck in `PENDING`) | **Transactional Outbox** (`outbox_events` in same ACID transaction) + relay with `FOR UPDATE SKIP LOCKED`. |
| **Duplicate Kafka message delivery** | Double stock reservation or double charge | **Idempotent Consumers** via `processed_events(event_id PK)` in same transaction as business state change. |
| **Client double-clicks Checkout** | Two orders created for one cart | **`Idempotency-Key` header** stored in `order_db.idempotency_keys` returning cached response. |
| **Two customers buy the last 1 item concurrently** | Negative stock / overselling | **Conditional SQL update** (`WHERE available_qty >= :qty`) + `@Version` + DB `CHECK (available_qty >= 0)`. |
| **Payment gateway times out (`504` / socket timeout)** | Unknown outcome; blind cancel risks free goods or double charge | Transition payment to **`UNKNOWN`** and order to **`PAYMENT_UNKNOWN`**; **Reconciliation job** queries provider before confirming or compensating. |
| **Inventory reserved, customer abandons or Saga stalls** | Stock permanently locked | **Reservation Expiry** (`expires_at` timestamp + scheduled cleanup releasing unconfirmed stock). |
| **Poison-pill Kafka event** | Consumer loop crashes endlessly | Bounded retries with exponential backoff → **Dead Letter Topic (`*.dlq`)** + Ops alert. |
| **Notification SMTP/email server down** | Blocking checkout or rolling back paid orders | `notification-service` is async and isolated; retries/DLQ locally without ever emitting a failure back to `order-service`. |

---

## 4. Kafka Event Catalog

All events use typed JSON `EventEnvelope<T>` (`eventId`, `eventType`, `eventVersion`, `occurredAt`, `correlationId`, `payload`).

| Topic | Event Type | Partition Key | Producer | Consumers |
| :--- | :--- | :--- | :--- | :--- |
| `commerceadda.order.created` | `order.created` (v1) | `orderId` | `order-service` | `inventory-service`, `cart-service` |
| `commerceadda.inventory.reserved` | `inventory.reserved` (v1) | `orderId` | `inventory-service` | `order-service` |
| `commerceadda.inventory.rejected` | `inventory.rejected` (v1) | `orderId` | `inventory-service` | `order-service` |
| `commerceadda.payment.initiated` | `payment.initiated` (v1) | `orderId` | `order-service` | `payment-service` |
| `commerceadda.payment.succeeded` | `payment.succeeded` (v1) | `orderId` | `payment-service` | `order-service`, `notification-service` |
| `commerceadda.payment.failed` | `payment.failed` (v1) | `orderId` | `payment-service` | `order-service`, `notification-service` |
| `commerceadda.inventory.release-requested` | `inventory.release.requested` (v1) | `orderId` | `order-service` | `inventory-service` |
| `commerceadda.order.confirmed` | `order.confirmed` (v1) | `orderId` | `order-service` | `notification-service` |
| `commerceadda.order.cancelled` | `order.cancelled` (v1) | `orderId` | `order-service` | `notification-service` |
| `commerceadda.notification.requested` | `notification.requested` (v1) | `orderId` | `order-service` / `identity-service` | `notification-service` |
| `commerceadda.*.dlq` | `<original>.dlq` | `orderId` | Spring Kafka `DeadLetterPublishingRecoverer` | Ops / Replay Tooling |
