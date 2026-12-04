package com.internplatform.interviewfeedback;

import jakarta.validation.constraints.Size;

public record EditCandidateFeedbackRequest(
        @Size(max = 2000) String strengths,
        @Size(max = 2000) String growthAreas,
        @Size(max = 2000) String summary
) {
}
