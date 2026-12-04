-- PATH Plus / Detailed Internship Fit (Phase 4): intern-side matching only — public internship
-- target skills vs. the intern's own CV evidence. Never reads company-only
-- screening_profiles/internship_rubrics (recruiter-only rubrics) — enforced by an ArchUnit test
-- forbidding com.internplatform.plus from importing com.internplatform.screening at all.
CREATE TABLE plus_internship_fit_analyses (
    id UUID PRIMARY KEY,

    intern_profile_id UUID NOT NULL,
    internship_id UUID NOT NULL,

    fit_score INT,
    analysis_json VARCHAR(4000),
    evidence_fingerprint VARCHAR(64) NOT NULL,
    model_version VARCHAR(50) NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_plus_internship_fit_analyses_intern_profile
        FOREIGN KEY (intern_profile_id) REFERENCES intern_profiles(id) ON DELETE CASCADE,
    CONSTRAINT fk_plus_internship_fit_analyses_internship
        FOREIGN KEY (internship_id) REFERENCES internships(id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uk_plus_internship_fit_analyses_profile_internship
    ON plus_internship_fit_analyses (intern_profile_id, internship_id);
