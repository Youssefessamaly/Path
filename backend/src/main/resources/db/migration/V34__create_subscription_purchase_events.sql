-- PATH Plus (Phase 1): idempotent ingestion log for Apple/Google/sandbox purchase notifications.
-- provider_event_id is the actual idempotency key — PurchaseEventRecorder inserts this row
-- first (ON CONFLICT DO NOTHING) and only applies a state transition to user_subscriptions if
-- the insert actually happened, so a redelivered webhook is a safe no-op rather than double
-- processing a renewal/refund.
CREATE TABLE subscription_purchase_events (
    id UUID PRIMARY KEY,

    subscription_id UUID,

    platform VARCHAR(20) NOT NULL,
    notification_type VARCHAR(100) NOT NULL,
    provider_event_id VARCHAR(300) NOT NULL,
    raw_payload_json VARCHAR(8000),

    outcome VARCHAR(20) NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_subscription_purchase_events_subscription
        FOREIGN KEY (subscription_id) REFERENCES user_subscriptions(id) ON DELETE SET NULL,

    CONSTRAINT chk_subscription_purchase_events_platform
        CHECK (platform IN ('APPLE_APP_STORE', 'GOOGLE_PLAY', 'SANDBOX_MANUAL')),
    CONSTRAINT chk_subscription_purchase_events_outcome
        CHECK (outcome IN ('PROCESSED', 'IGNORED_DUPLICATE', 'FAILED'))
);

CREATE UNIQUE INDEX uk_subscription_purchase_events_provider_event_id
    ON subscription_purchase_events (provider_event_id);

CREATE INDEX idx_subscription_purchase_events_subscription_id
    ON subscription_purchase_events (subscription_id);
