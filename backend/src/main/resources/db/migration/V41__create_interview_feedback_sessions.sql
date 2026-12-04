-- PATH Plus / Interview Feedback & Growth (Phase 3): one recorded interview round for an
-- application. company_profile_id is denormalized from internship_applications -> internships
-- (same reasoning as ats_application_states.company_profile_id) so every company-side query
-- here can check ownership without an extra join. Deliberately independent of
-- internship_applications.status — a session existing here never overrides or duplicates the
-- application's own public APPLIED/ACCEPTED/REJECTED outcome.
CREATE TABLE interview_feedback_sessions (
    id UUID PRIMARY KEY,

    application_id UUID NOT NULL,
    company_profile_id UUID NOT NULL,
    interviewer_user_id UUID,
    stage_id UUID,

    scheduled_at TIMESTAMP WITH TIME ZONE NOT NULL,
    conducted_at TIMESTAMP WITH TIME ZONE,

    created_by_user_id UUID NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_interview_feedback_sessions_application
        FOREIGN KEY (application_id) REFERENCES internship_applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_feedback_sessions_company
        FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_feedback_sessions_interviewer
        FOREIGN KEY (interviewer_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_interview_feedback_sessions_stage
        FOREIGN KEY (stage_id) REFERENCES ats_stages(id) ON DELETE SET NULL,
    CONSTRAINT fk_interview_feedback_sessions_created_by
        FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE RESTRICT
);

CREATE INDEX idx_interview_feedback_sessions_application
    ON interview_feedback_sessions (application_id);

CREATE INDEX idx_interview_feedback_sessions_company
    ON interview_feedback_sessions (company_profile_id);
