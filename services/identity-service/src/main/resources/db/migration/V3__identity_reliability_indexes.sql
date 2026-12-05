-- Hot-path indexes for identity lookups & active refresh token cleanup
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_expires_active
    ON refresh_tokens(expires_at)
    WHERE revoked_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_addresses_user_default
    ON addresses(user_id, is_default);
