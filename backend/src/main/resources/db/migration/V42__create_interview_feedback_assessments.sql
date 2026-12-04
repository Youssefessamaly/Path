-- PATH Plus / Interview Feedback & Growth (Phase 3): internal-only assessment — never surfaced
-- to any intern-facing DTO (see CandidateFeedback in V43 for the separate, explicitly
-- publishable candidate-facing content).
CREATE TABLE interview_feedback_assessments (
    id UUID PRIMARY KEY,

    session_id UUID NOT NULL,

    overall_rating VARCHAR(20),
    structured_scores_json VARCHAR(4000),
    internal_notes VARCHAR(4000),

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_interview_feedback_assessments_session
        FOREIGN KEY (session_id) REFERENCES interview_feedback_sessions(id) ON DELETE CASCADE,

    CONSTRAINT chk_interview_feedback_assessments_rating
        CHECK (overall_rating IS NULL OR overall_rating IN ('STRONG_YES', 'YES', 'NEUTRAL', 'NO', 'STRONG_NO'))
);

CREATE UNIQUE INDEX uk_interview_feedback_assessments_session
    ON interview_feedback_assessments (session_id);
