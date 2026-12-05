-- Hot-path notification monitoring index for failed/pending alert queries
CREATE INDEX IF NOT EXISTS idx_notifications_status_created
    ON notifications(status, created_at DESC);
