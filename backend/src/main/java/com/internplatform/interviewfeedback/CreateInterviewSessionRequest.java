package com.internplatform.interviewfeedback;

import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CreateInterviewSessionRequest(
        @NotNull OffsetDateTime scheduledAt,
        UUID interviewerUserId,
        UUID stageId
) {
}
