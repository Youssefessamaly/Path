-- Blocks are marketplace-scoped: a company and intern cannot interact if either side blocks.
CREATE TABLE marketplace_blocks (
    id UUID PRIMARY KEY,
    intern_profile_id UUID NOT NULL REFERENCES intern_profiles(id) ON DELETE CASCADE,
    company_profile_id UUID NOT NULL REFERENCES company_profiles(id) ON DELETE CASCADE,
    initiated_by VARCHAR(10) NOT NULL CHECK (initiated_by IN ('INTERN','COMPANY')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (intern_profile_id, company_profile_id, initiated_by)
);
CREATE INDEX idx_marketplace_blocks_company ON marketplace_blocks(company_profile_id, intern_profile_id);
CREATE TABLE moderation_reports (
    id UUID PRIMARY KEY,
    reporter_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_type VARCHAR(20) NOT NULL CHECK (target_type IN ('INTERNSHIP','COMPANY','APPLICANT')),
    target_id UUID NOT NULL,
    internship_id UUID REFERENCES internships(id) ON DELETE SET NULL,
    company_profile_id UUID REFERENCES company_profiles(id) ON DELETE CASCADE,
    intern_profile_id UUID REFERENCES intern_profiles(id) ON DELETE CASCADE,
    reason VARCHAR(30) NOT NULL CHECK (reason IN ('FRAUD','HARASSMENT','INAPPROPRIATE','DISCRIMINATION','SPAM','OTHER')),
    details VARCHAR(1000) NOT NULL DEFAULT '',
    target_name_snapshot VARCHAR(250),
    content_snapshot TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','DISMISSED','ACTIONED')),
    resolution VARCHAR(30),
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX moderation_one_pending_report ON moderation_reports(reporter_user_id,target_type,target_id) WHERE status='PENDING';
CREATE INDEX moderation_report_queue ON moderation_reports(status,created_at);
-- Central database predicate for company-side applicant lists, CVs, ATS and screening.
CREATE VIEW moderation_visible_applications AS
SELECT a.* FROM internship_applications a
JOIN internships i ON i.id=a.internship_id
JOIN company_profiles c ON c.id=i.company_profile_id
JOIN intern_profiles p ON p.id=a.intern_profile_id
JOIN users u ON u.id=p.user_id
WHERE u.enabled AND c.approval_status='APPROVED' AND NOT EXISTS (SELECT 1 FROM marketplace_blocks b
 WHERE b.intern_profile_id=a.intern_profile_id AND b.company_profile_id=i.company_profile_id);
-- An intern may also hide one listing without blocking its employer.
CREATE TABLE moderation_hidden_listings (
    id UUID PRIMARY KEY,
    intern_profile_id UUID NOT NULL REFERENCES intern_profiles(id) ON DELETE CASCADE,
    internship_id UUID NOT NULL REFERENCES internships(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(intern_profile_id,internship_id)
);
