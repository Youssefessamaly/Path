package com.internplatform.interviewfeedback;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Used for the COMPANY-side view (drafting/approving/publishing) — includes status/approval
 *  metadata a candidate never needs to see. See interviewfeedback.intern (added alongside the
 *  free candidate-facing endpoint) for the published-only, intern-facing shape. */
public record CandidateFeedbackResponse(
        UUID sessionId,
        FeedbackStatus status,
        String strengths,
        String growthAreas,
        String summary,
        UUID approvedByUserId,
        OffsetDateTime approvedAt,
        OffsetDateTime publishedAt
) {

    static CandidateFeedbackResponse from(CandidateFeedback feedback) {
        return new CandidateFeedbackResponse(
                feedback.getSessionId(), feedback.getStatus(), feedback.getStrengths(),
                feedback.getGrowthAreas(), feedback.getSummary(), feedback.getApprovedByUserId(),
                feedback.getApprovedAt(), feedback.getPublishedAt());
    }
}
