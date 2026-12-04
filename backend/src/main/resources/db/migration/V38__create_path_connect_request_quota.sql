-- PATH Plus / PATH Connect (Phase 2): per-student, per-calendar-month request counter.
-- period_month is stored as literal 'YYYY-MM' text — deterministic, no timezone-boundary
-- ambiguity (unlike deriving "this month" from created_at ranges at query time). See
-- PathConnectQuotaService for the lazy-create-then-lock pattern that makes incrementing this
-- safe under real concurrency.
CREATE TABLE path_connect_request_quota (
    id UUID PRIMARY KEY,

    intern_user_id UUID NOT NULL,
    period_month VARCHAR(7) NOT NULL,

    request_count INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_path_connect_request_quota_intern
        FOREIGN KEY (intern_user_id) REFERENCES users(id) ON DELETE CASCADE,

    CONSTRAINT chk_path_connect_request_quota_period_month
        CHECK (period_month ~ '^[0-9]{4}-[0-9]{2}$')
);

CREATE UNIQUE INDEX uk_path_connect_request_quota_intern_period
    ON path_connect_request_quota (intern_user_id, period_month);
