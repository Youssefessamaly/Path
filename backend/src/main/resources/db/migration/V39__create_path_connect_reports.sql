-- PATH Plus / PATH Connect (Phase 2): a REAL end-user report, unlike admin_moderation_flags
-- (whose raised_by_admin_id is NOT NULL and structurally means "an admin raised this" — see
-- that table's own migration comment). Kept as its own table rather than forced through
-- admin_moderation_flags for exactly that reason; reviewed through a separate admin endpoint
-- that still writes to the existing admin_audit_log.
CREATE TABLE path_connect_reports (
    id UUID PRIMARY KEY,

    reporter_user_id UUID NOT NULL,
    reported_representative_id UUID NOT NULL,
    request_id UUID,

    reason VARCHAR(30) NOT NULL,
    details VARCHAR(1000),

    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    reviewed_by_admin_id UUID,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    resolution_note VARCHAR(2000),

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_path_connect_reports_reporter
        FOREIGN KEY (reporter_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_path_connect_reports_representative
        FOREIGN KEY (reported_representative_id) REFERENCES path_connect_representatives(id) ON DELETE CASCADE,
    CONSTRAINT fk_path_connect_reports_request
        FOREIGN KEY (request_id) REFERENCES path_connect_requests(id) ON DELETE SET NULL,
    CONSTRAINT fk_path_connect_reports_reviewed_by
        FOREIGN KEY (reviewed_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,

    CONSTRAINT chk_path_connect_reports_reason
        CHECK (reason IN ('INAPPROPRIATE_CONTENT', 'HARASSMENT', 'SPAM', 'OTHER')),
    CONSTRAINT chk_path_connect_reports_status
        CHECK (status IN ('OPEN', 'REVIEWED', 'DISMISSED'))
);

CREATE INDEX idx_path_connect_reports_status
    ON path_connect_reports (status);

CREATE INDEX idx_path_connect_reports_representative
    ON path_connect_reports (reported_representative_id);
