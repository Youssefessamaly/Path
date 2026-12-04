-- PATH Plus / PATH Connect (Phase 2): a student's structured, asynchronous request to one
-- representative. representative_id (not company_profile_id) is what every company-side
-- query filters on — see CompanyConnectRequestController — so one representative's inbox is
-- structurally incapable of returning another representative's requests, even within the same
-- company.
CREATE TABLE path_connect_requests (
    id UUID PRIMARY KEY,

    representative_id UUID NOT NULL,
    intern_user_id UUID NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    message VARCHAR(1000) NOT NULL,
    response_message VARCHAR(1000),
    responded_at TIMESTAMP WITH TIME ZONE,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_path_connect_requests_representative
        FOREIGN KEY (representative_id) REFERENCES path_connect_representatives(id) ON DELETE CASCADE,
    CONSTRAINT fk_path_connect_requests_intern
        FOREIGN KEY (intern_user_id) REFERENCES users(id) ON DELETE CASCADE,

    CONSTRAINT chk_path_connect_requests_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'WITHDRAWN'))
);

CREATE INDEX idx_path_connect_requests_intern_created
    ON path_connect_requests (intern_user_id, created_at DESC);

CREATE INDEX idx_path_connect_requests_representative_status
    ON path_connect_requests (representative_id, status);
