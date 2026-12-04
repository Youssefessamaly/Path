package com.internplatform.interviewfeedback;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Free for every intern — published-only, candidate-facing fields exclusively. Never include
 *  InterviewAssessment's internal notes/rating/structured scores, and never include a
 *  CandidateFeedback row whose status isn't PUBLISHED (see InternInterviewFeedbackService). */
public record InternCandidateFeedbackResponse(
        UUID sessionId,
        String strengths,
        String growthAreas,
        String summary,
        OffsetDateTime publishedAt
) {

    static InternCandidateFeedbackResponse from(CandidateFeedback feedback) {
        return new InternCandidateFeedbackResponse(
                feedback.getSessionId(), feedback.getStrengths(), feedback.getGrowthAreas(),
                feedback.getSummary(), feedback.getPublishedAt());
    }
}
