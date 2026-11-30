-- Admin Portal (Batch 1): audit log for sensitive administrative actions, plus a SUSPENDED
-- company approval status distinct from REJECTED ("never approved") so an admin revoking an
-- already-approved company's access is never recorded as if it had failed initial review.

ALTER TABLE company_profiles
    DROP CONSTRAINT chk_company_profiles_approval_status;

ALTER TABLE company_profiles
    ADD CONSTRAINT chk_company_profiles_approval_status
        CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED'));

-- Append-only; a row is never updated or deleted once written. Nullable target_id/metadata
-- cover actions that don't target a single entity (e.g. a filtered export). metadata_json never
-- contains a password, token, storage credential, or full CV/body text — see AdminAuditLogger.
CREATE TABLE admin_audit_log (
    id UUID PRIMARY KEY,

    admin_user_id UUID NOT NULL,
    action VARCHAR(100) NOT NULL,
    target_type VARCHAR(50),
    target_id UUID,
    outcome VARCHAR(20) NOT NULL,
    metadata_json VARCHAR(2000),

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_admin_audit_log_admin_user
        FOREIGN KEY (admin_user_id)
        REFERENCES users(id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_admin_audit_log_outcome
        CHECK (outcome IN ('SUCCESS', 'FAILURE'))
);

CREATE INDEX idx_admin_audit_log_created_at
    ON admin_audit_log (created_at DESC);

CREATE INDEX idx_admin_audit_log_target
    ON admin_audit_log (target_type, target_id);
