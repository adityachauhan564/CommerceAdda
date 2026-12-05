-- Hot-path correlation tracing and seller sub-order fulfillment queue indexes
CREATE INDEX IF NOT EXISTS idx_orders_correlation_id
    ON orders(correlation_id)
    WHERE correlation_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_seller_sub_orders_seller_status_created
    ON seller_sub_orders(seller_id, status, created_at DESC);
