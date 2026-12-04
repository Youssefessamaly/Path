package com.internplatform.interviewfeedback;

import java.time.OffsetDateTime;
import java.util.UUID;

public record InterviewSessionResponse(
        UUID id,
        UUID applicationId,
        UUID interviewerUserId,
        UUID stageId,
        OffsetDateTime scheduledAt,
        OffsetDateTime conductedAt,
        OffsetDateTime createdAt
) {

    static InterviewSessionResponse from(InterviewSession session) {
        return new InterviewSessionResponse(
                session.getId(), session.getApplicationId(), session.getInterviewerUserId(),
                session.getStageId(), session.getScheduledAt(), session.getConductedAt(), session.getCreatedAt());
    }
}
