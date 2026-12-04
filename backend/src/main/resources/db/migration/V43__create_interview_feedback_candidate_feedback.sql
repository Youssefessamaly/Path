-- PATH Plus / Interview Feedback & Growth (Phase 3): candidate-facing content, deliberately a
-- separate entity from interview_feedback_assessments (V42) — see that table's own comment.
-- DRAFT -> PENDING_APPROVAL -> APPROVED -> PUBLISHED. Any active company member can draft/
-- submit; only the company OWNER can approve/publish (see CandidateFeedbackService).
CREATE TABLE interview_feedback_candidate_feedback (
    id UUID PRIMARY KEY,

    session_id UUID NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',

    strengths VARCHAR(2000),
    growth_areas VARCHAR(2000),
    summary VARCHAR(2000),

    approved_by_user_id UUID,
    approved_at TIMESTAMP WITH TIME ZONE,
    published_at TIMESTAMP WITH TIME ZONE,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_interview_feedback_candidate_feedback_session
        FOREIGN KEY (session_id) REFERENCES interview_feedback_sessions(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_feedback_candidate_feedback_approved_by
        FOREIGN KEY (approved_by_user_id) REFERENCES users(id) ON DELETE RESTRICT,

    CONSTRAINT chk_interview_feedback_candidate_feedback_status
        CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PUBLISHED'))
);

CREATE UNIQUE INDEX uk_interview_feedback_candidate_feedback_session
    ON interview_feedback_candidate_feedback (session_id);
