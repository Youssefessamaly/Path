-- PATH Plus / CV Intelligence Pro (Phase 4): one cached analysis snapshot per intern.
-- evidence_fingerprint is a SHA-256 of the intern's sorted (skillId, evidenceStrength) pairs —
-- see CvIntelligenceService — so a new analysis is only generated when the underlying CV
-- evidence actually changes, not on every read.
CREATE TABLE plus_cv_analyses (
    id UUID PRIMARY KEY,

    intern_profile_id UUID NOT NULL,
    evidence_fingerprint VARCHAR(64) NOT NULL,
    analysis_json VARCHAR(8000),
    model_version VARCHAR(50) NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_plus_cv_analyses_intern_profile
        FOREIGN KEY (intern_profile_id) REFERENCES intern_profiles(id) ON DELETE CASCADE
);

CREATE INDEX idx_plus_cv_analyses_profile_created
    ON plus_cv_analyses (intern_profile_id, created_at DESC);
