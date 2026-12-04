-- PATH Plus / PATH Connect (Phase 2): per-company opt-in + capacity for career-guidance
-- requests. A missing row means "never configured" (treated as disabled with the default
-- capacity) — a row is only created the first time a company owner saves settings, see
-- CompanyPathConnectSettingsService.
CREATE TABLE path_connect_company_settings (
    id UUID PRIMARY KEY,

    company_profile_id UUID NOT NULL,

    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    monthly_request_capacity INT NOT NULL DEFAULT 50,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_path_connect_company_settings_company
        FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE,

    CONSTRAINT chk_path_connect_company_settings_capacity
        CHECK (monthly_request_capacity > 0)
);

CREATE UNIQUE INDEX uk_path_connect_company_settings_company
    ON path_connect_company_settings (company_profile_id);
