-- PATH Plus / PATH Connect (Phase 2): a company representative is an existing COMPANY-role user
-- (already an OWNER or ACTIVE ats_company_members row — see PathConnectRepresentativeGuard)
-- additionally opted into giving career guidance. user_id is UNIQUE: one user can be a
-- representative of at most one company at a time, by construction.
CREATE TABLE path_connect_representatives (
    id UUID PRIMARY KEY,

    company_profile_id UUID NOT NULL,
    user_id UUID NOT NULL,
    invited_by_user_id UUID NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'INVITED',

    display_name VARCHAR(150) NOT NULL,
    title VARCHAR(150),
    bio VARCHAR(1000),

    accepted_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_path_connect_representatives_company
        FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE,
    CONSTRAINT fk_path_connect_representatives_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_path_connect_representatives_invited_by
        FOREIGN KEY (invited_by_user_id) REFERENCES users(id) ON DELETE RESTRICT,

    CONSTRAINT chk_path_connect_representatives_status
        CHECK (status IN ('INVITED', 'ACTIVE', 'DECLINED', 'REVOKED'))
);

CREATE UNIQUE INDEX uk_path_connect_representatives_user
    ON path_connect_representatives (user_id);

CREATE INDEX idx_path_connect_representatives_company_status
    ON path_connect_representatives (company_profile_id, status);
