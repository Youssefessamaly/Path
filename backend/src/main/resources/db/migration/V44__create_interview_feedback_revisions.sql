-- PATH Plus / Interview Feedback & Growth (Phase 3): append-only audit trail, written only when
-- an already-PUBLISHED candidate_feedback row is edited (see
-- CandidateFeedbackService.editAfterPublish) — captures the content as it stood immediately
-- before the edit. previous_status/new_status exist for completeness (a future action that
-- changes status itself, e.g. unpublishing, would also write one of these) even though every
-- row written by editAfterPublish today has previous_status = new_status = 'PUBLISHED'.
CREATE TABLE interview_feedback_revisions (
    id UUID PRIMARY KEY,

    candidate_feedback_id UUID NOT NULL,
    edited_by_user_id UUID NOT NULL,

    previous_strengths VARCHAR(2000),
    previous_growth_areas VARCHAR(2000),
    previous_summary VARCHAR(2000),
    previous_status VARCHAR(20) NOT NULL,
    new_status VARCHAR(20) NOT NULL,

    edited_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_interview_feedback_revisions_feedback
        FOREIGN KEY (candidate_feedback_id) REFERENCES interview_feedback_candidate_feedback(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_feedback_revisions_edited_by
        FOREIGN KEY (edited_by_user_id) REFERENCES users(id) ON DELETE RESTRICT
);

CREATE INDEX idx_interview_feedback_revisions_feedback
    ON interview_feedback_revisions (candidate_feedback_id, edited_at DESC);
