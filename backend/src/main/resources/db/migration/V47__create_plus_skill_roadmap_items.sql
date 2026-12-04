-- PATH Plus / Personalized Skill-Gap Roadmap (Phase 4): aggregates source-backed suggestions
-- from CV Intelligence Pro (CV_GAP), released interview feedback (INTERVIEW_FEEDBACK), and
-- Detailed Internship Fit (INTERNSHIP_FIT) into one list. source_reference_id is deliberately
-- NOT foreign-key-constrained — it points into a different table depending on source_type
-- (NULL for CV_GAP, a candidate_feedback id for INTERVIEW_FEEDBACK, an internship id for
-- INTERNSHIP_FIT) — see RoadmapService for the per-type meaning. status is the one field a
-- refresh must never overwrite on an existing row — see RoadmapService's Javadoc.
CREATE TABLE plus_skill_roadmap_items (
    id UUID PRIMARY KEY,

    intern_profile_id UUID NOT NULL,
    skill_id UUID,

    title VARCHAR(200) NOT NULL,
    description VARCHAR(1000),

    source_type VARCHAR(20) NOT NULL,
    source_reference_id UUID,

    status VARCHAR(20) NOT NULL DEFAULT 'TODO',

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_plus_skill_roadmap_items_intern_profile
        FOREIGN KEY (intern_profile_id) REFERENCES intern_profiles(id) ON DELETE CASCADE,
    CONSTRAINT fk_plus_skill_roadmap_items_skill
        FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE SET NULL,

    CONSTRAINT chk_plus_skill_roadmap_items_source_type
        CHECK (source_type IN ('CV_GAP', 'INTERVIEW_FEEDBACK', 'INTERNSHIP_FIT')),
    CONSTRAINT chk_plus_skill_roadmap_items_status
        CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE', 'DISMISSED'))
);

CREATE INDEX idx_plus_skill_roadmap_items_profile
    ON plus_skill_roadmap_items (intern_profile_id, created_at DESC);
