CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    order_id UUID,
    event_id VARCHAR(120),
    event_type VARCHAR(100) NOT NULL,
    category VARCHAR(32) NOT NULL,
    channel VARCHAR(32) NOT NULL,
    template VARCHAR(100) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    recipient_email VARCHAR(255),
    status VARCHAR(32) NOT NULL,
    read_at TIMESTAMPTZ,
    error_message TEXT,
    correlation_id VARCHAR(120),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at TIMESTAMPTZ
);

CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_user_unread ON notifications (user_id, channel, read_at);
CREATE INDEX idx_notifications_order_id ON notifications (order_id);
CREATE UNIQUE INDEX uk_notifications_event_channel ON notifications (event_id, channel) WHERE event_id IS NOT NULL;

CREATE TABLE notification_preferences (
    user_id UUID PRIMARY KEY,
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    order_updates_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    payment_updates_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    marketing_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    override_email VARCHAR(255),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE processed_events (
    event_id VARCHAR(120) PRIMARY KEY,
    event_type VARCHAR(120) NOT NULL,
    consumer_group VARCHAR(120) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
