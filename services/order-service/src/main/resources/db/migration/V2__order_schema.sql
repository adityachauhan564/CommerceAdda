CREATE TABLE orders (
    id                      UUID PRIMARY KEY,
    order_number            VARCHAR(32) NOT NULL UNIQUE,
    user_id                 UUID NOT NULL,
    status                  VARCHAR(40) NOT NULL,
    currency                VARCHAR(3) NOT NULL DEFAULT 'INR',
    subtotal_amount         NUMERIC(12, 2) NOT NULL,
    tax_amount              NUMERIC(12, 2) NOT NULL,
    shipping_amount         NUMERIC(12, 2) NOT NULL,
    total_amount            NUMERIC(12, 2) NOT NULL,
    shipping_label          VARCHAR(64) NOT NULL,
    shipping_recipient_name VARCHAR(150) NOT NULL,
    shipping_phone          VARCHAR(30) NOT NULL,
    shipping_line1          VARCHAR(255) NOT NULL,
    shipping_line2          VARCHAR(255),
    shipping_city           VARCHAR(100) NOT NULL,
    shipping_state          VARCHAR(100) NOT NULL,
    shipping_postal_code    VARCHAR(20) NOT NULL,
    shipping_country        VARCHAR(80) NOT NULL,
    payment_method          VARCHAR(32) NOT NULL,
    payment_reference       VARCHAR(128),
    correlation_id          VARCHAR(100),
    cancellation_reason     VARCHAR(500),
    version                 BIGINT NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL,
    updated_at              TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_orders_user_created ON orders (user_id, created_at DESC);
CREATE INDEX idx_orders_status_created ON orders (status, created_at DESC);

CREATE TABLE seller_sub_orders (
    id               UUID PRIMARY KEY,
    order_id         UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    seller_id        UUID NOT NULL,
    sub_order_number VARCHAR(40) NOT NULL UNIQUE,
    status           VARCHAR(40) NOT NULL,
    currency         VARCHAR(3) NOT NULL DEFAULT 'INR',
    subtotal_amount  NUMERIC(12, 2) NOT NULL,
    tax_amount       NUMERIC(12, 2) NOT NULL,
    shipping_amount  NUMERIC(12, 2) NOT NULL,
    total_amount     NUMERIC(12, 2) NOT NULL,
    tracking_number  VARCHAR(100),
    carrier          VARCHAR(80),
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_seller_sub_orders_order_seller UNIQUE (order_id, seller_id)
);

CREATE INDEX idx_seller_sub_orders_seller_created ON seller_sub_orders (seller_id, created_at DESC);

CREATE TABLE order_items (
    id                  UUID PRIMARY KEY,
    order_id            UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    seller_sub_order_id UUID NOT NULL REFERENCES seller_sub_orders (id) ON DELETE CASCADE,
    product_id          UUID NOT NULL,
    seller_id           UUID NOT NULL,
    sku                 VARCHAR(64) NOT NULL,
    title               VARCHAR(200) NOT NULL,
    slug                VARCHAR(220),
    image_url           VARCHAR(512),
    unit_price          NUMERIC(12, 2) NOT NULL,
    currency            VARCHAR(3) NOT NULL DEFAULT 'INR',
    quantity            INTEGER NOT NULL CHECK (quantity > 0),
    line_total          NUMERIC(12, 2) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);
CREATE INDEX idx_order_items_sub_order_id ON order_items (seller_sub_order_id);

CREATE TABLE order_status_history (
    id          UUID PRIMARY KEY,
    order_id    UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    from_status VARCHAR(40),
    to_status   VARCHAR(40) NOT NULL,
    reason      VARCHAR(500),
    actor_id    UUID,
    created_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_order_status_history_order_created ON order_status_history (order_id, created_at ASC);

CREATE TABLE saga_instances (
    id             UUID PRIMARY KEY,
    order_id       UUID NOT NULL UNIQUE REFERENCES orders (id) ON DELETE CASCADE,
    current_step   VARCHAR(50) NOT NULL,
    status         VARCHAR(32) NOT NULL,
    failure_reason VARCHAR(500),
    retry_count    INTEGER NOT NULL DEFAULT 0,
    next_retry_at  TIMESTAMPTZ,
    version        BIGINT NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_saga_instances_status_retry ON saga_instances (status, next_retry_at);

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

CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at ASC);

CREATE TABLE idempotency_keys (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash    VARCHAR(64) NOT NULL,
    order_id        UUID,
    response_status INTEGER NOT NULL,
    response_body   TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_order_idempotency_user_key UNIQUE (user_id, idempotency_key)
);

CREATE INDEX idx_order_idempotency_expires_at ON idempotency_keys (expires_at);
