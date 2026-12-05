ALTER TABLE outbox_events
    ADD COLUMN topic VARCHAR(150),
    ADD COLUMN partition_key VARCHAR(128),
    ADD COLUMN retry_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN next_attempt_at TIMESTAMPTZ,
    ADD COLUMN last_error VARCHAR(500);

CREATE INDEX idx_payment_outbox_pending_next
    ON outbox_events (status, next_attempt_at, created_at ASC);

CREATE TABLE processed_events (
    event_id       VARCHAR(128) PRIMARY KEY,
    event_type     VARCHAR(100) NOT NULL,
    consumer_group VARCHAR(100) NOT NULL,
    processed_at   TIMESTAMPTZ NOT NULL
);
