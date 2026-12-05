-- Hot-path storefront & seller catalog query indexes
CREATE INDEX IF NOT EXISTS idx_products_active_seller_created
    ON products(active, seller_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_products_active_brand
    ON products(active, brand);

CREATE INDEX IF NOT EXISTS idx_products_slug_lower
    ON products(LOWER(slug));
