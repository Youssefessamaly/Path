package com.internplatform.interviewfeedback;

import jakarta.validation.constraints.Size;

import java.util.Map;

public record UpdateAssessmentRequest(
        OverallRating overallRating,
        Map<String, Object> structuredScores,
        @Size(max = 4000) String internalNotes
) {
}
