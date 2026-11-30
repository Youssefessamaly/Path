-- Admin Portal (Batch 2): minimal admin-initiated moderation. PATH has no user-facing "report"
-- button anywhere today (mobile or company-web) — this is deliberately an ADMIN-raised flag on
-- a user/company/internship, not a representation of end-user reports that don't exist.
CREATE TABLE admin_moderation_flags (
    id UUID PRIMARY KEY,

    target_type VARCHAR(50) NOT NULL,
    target_id UUID NOT NULL,

    raised_by_admin_id UUID NOT NULL,
    note VARCHAR(2000) NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',

    resolved_by_admin_id UUID,
    resolved_at TIMESTAMP WITH TIME ZONE,
    resolution_note VARCHAR(2000),

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_admin_moderation_flags_raised_by
        FOREIGN KEY (raised_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_admin_moderation_flags_resolved_by
        FOREIGN KEY (resolved_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,

    CONSTRAINT chk_admin_moderation_flags_target_type
        CHECK (target_type IN ('USER', 'COMPANY_PROFILE', 'INTERNSHIP')),
    CONSTRAINT chk_admin_moderation_flags_status
        CHECK (status IN ('OPEN', 'RESOLVED'))
);

CREATE INDEX idx_admin_moderation_flags_target
    ON admin_moderation_flags (target_type, target_id);

CREATE INDEX idx_admin_moderation_flags_status
    ON admin_moderation_flags (status);
