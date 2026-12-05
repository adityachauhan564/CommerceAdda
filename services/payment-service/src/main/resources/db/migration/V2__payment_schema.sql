CREATE TABLE payments (
    id                      UUID PRIMARY KEY,
    order_id                UUID NOT NULL UNIQUE,
    user_id                 UUID NOT NULL,
    amount                  NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    currency                VARCHAR(3) NOT NULL DEFAULT 'INR',
    payment_method          VARCHAR(32) NOT NULL,
    status                  VARCHAR(32) NOT NULL,
    provider_reference      VARCHAR(128) UNIQUE,
    failure_reason          VARCHAR(500),
    idempotency_key         VARCHAR(128) NOT NULL UNIQUE,
    request_hash            VARCHAR(64) NOT NULL,
    simulated_outcome       VARCHAR(32),
    reconciliation_attempts INTEGER NOT NULL DEFAULT 0,
    next_reconciliation_at  TIMESTAMPTZ,
    refund_reference        VARCHAR(128),
    refunded_at             TIMESTAMPTZ,
    correlation_id          VARCHAR(100),
    version                 BIGINT NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL,
    updated_at              TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_payments_user_created ON payments (user_id, created_at DESC);
CREATE INDEX idx_payments_status_reconcile ON payments (status, next_reconciliation_at);

CREATE TABLE payment_attempts (
    id                 UUID PRIMARY KEY,
    payment_id         UUID NOT NULL REFERENCES payments (id) ON DELETE CASCADE,
    attempt_number     INTEGER NOT NULL,
    attempt_type       VARCHAR(32) NOT NULL,
    outcome            VARCHAR(32) NOT NULL,
    provider_reference VARCHAR(128),
    response_code      VARCHAR(64),
    message            VARCHAR(500),
    created_at         TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_payment_attempts_payment_created ON payment_attempts (payment_id, created_at ASC);

CREATE TABLE webhook_events (
    id                 UUID PRIMARY KEY,
    provider_event_id  VARCHAR(128) NOT NULL UNIQUE,
    event_type         VARCHAR(64) NOT NULL,
    order_id           UUID,
    provider_reference VARCHAR(128),
    signature          VARCHAR(128) NOT NULL,
    payload            TEXT NOT NULL,
    status             VARCHAR(32) NOT NULL,
    received_at        TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_webhook_events_order_id ON webhook_events (order_id);

CREATE TABLE outbox_events (
    id             UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id   UUID NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    payload        TEXT NOT NULL,
    correlation_id VARCHAR(100),
    status         VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at     TIMESTAMPTZ NOT NULL,
    published_at   TIMESTAMPTZ
);

CREATE INDEX idx_payment_outbox_status_created ON outbox_events (status, created_at ASC);
