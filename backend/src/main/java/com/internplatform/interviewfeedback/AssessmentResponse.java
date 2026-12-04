package com.internplatform.interviewfeedback;

import java.util.UUID;

/** Company-internal only — see InterviewAssessment's Javadoc. Never constructed for, or
 *  returned from, any intern-facing controller. */
public record AssessmentResponse(
        UUID sessionId,
        OverallRating overallRating,
        String structuredScoresJson,
        String internalNotes
) {

    static AssessmentResponse from(InterviewAssessment assessment) {
        return new AssessmentResponse(assessment.getSessionId(), assessment.getOverallRating(),
                assessment.getStructuredScoresJson(), assessment.getInternalNotes());
    }
}
