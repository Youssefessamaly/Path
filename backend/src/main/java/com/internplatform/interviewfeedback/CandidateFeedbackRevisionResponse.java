package com.internplatform.interviewfeedback;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CandidateFeedbackRevisionResponse(
        UUID id,
        UUID editedByUserId,
        String previousStrengths,
        String previousGrowthAreas,
        String previousSummary,
        FeedbackStatus previousStatus,
        FeedbackStatus newStatus,
        OffsetDateTime editedAt
) {

    static CandidateFeedbackRevisionResponse from(CandidateFeedbackRevision revision) {
        return new CandidateFeedbackRevisionResponse(
                revision.getId(), revision.getEditedByUserId(), revision.getPreviousStrengths(),
                revision.getPreviousGrowthAreas(), revision.getPreviousSummary(),
                revision.getPreviousStatus(), revision.getNewStatus(), revision.getEditedAt());
    }
}
