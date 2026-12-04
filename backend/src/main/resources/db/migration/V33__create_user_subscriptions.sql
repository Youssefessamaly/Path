-- PATH Plus (Phase 1): server-side subscription entitlements. Status is written only by
-- webhook/sync processing (see EntitlementService) and never derived from the period dates
-- alone, so a delayed renewal webhook cannot make an otherwise-active subscription flap to
-- EXPIRED and back within the same request.
CREATE TABLE user_subscriptions (
    id UUID PRIMARY KEY,

    user_id UUID NOT NULL,

    platform VARCHAR(20) NOT NULL,
    product_id VARCHAR(100) NOT NULL,
    original_transaction_id VARCHAR(200),

    status VARCHAR(20) NOT NULL,
    environment VARCHAR(20) NOT NULL,

    current_period_start TIMESTAMP WITH TIME ZONE NOT NULL,
    current_period_end TIMESTAMP WITH TIME ZONE NOT NULL,
    grace_period_end TIMESTAMP WITH TIME ZONE,
    auto_renew_status BOOLEAN NOT NULL DEFAULT TRUE,

    revoked_reason VARCHAR(500),
    granted_by_admin_id UUID,
    grant_note VARCHAR(500),

    version BIGINT NOT NULL DEFAULT 0,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_user_subscriptions_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_subscriptions_granted_by_admin
        FOREIGN KEY (granted_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,

    CONSTRAINT chk_user_subscriptions_platform
        CHECK (platform IN ('APPLE_APP_STORE', 'GOOGLE_PLAY', 'SANDBOX_MANUAL')),
    CONSTRAINT chk_user_subscriptions_status
        CHECK (status IN ('ACTIVE', 'GRACE', 'EXPIRED', 'REVOKED')),
    CONSTRAINT chk_user_subscriptions_environment
        CHECK (environment IN ('SANDBOX', 'PRODUCTION'))
);

CREATE INDEX idx_user_subscriptions_user_id
    ON user_subscriptions (user_id);

CREATE INDEX idx_user_subscriptions_status
    ON user_subscriptions (status);

-- Postgres treats every NULL as distinct, so SANDBOX_MANUAL rows (which have no
-- original_transaction_id) never collide here; only two real store transactions for the
-- same platform+id would.
CREATE UNIQUE INDEX uk_user_subscriptions_platform_transaction
    ON user_subscriptions (platform, original_transaction_id)
    WHERE original_transaction_id IS NOT NULL;
