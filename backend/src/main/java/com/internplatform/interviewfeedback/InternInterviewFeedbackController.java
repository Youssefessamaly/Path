package com.internplatform.interviewfeedback;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** PATH Plus-gated — returns 402 for an inactive subscription (see
 *  InternInterviewFeedbackService.listPublished). See InternInterviewFeedbackService's Javadoc
 *  for the published-only guarantee, which holds regardless of subscription status. */
@RestController
@RequestMapping("/api/v1/intern/applications/{applicationId}/interview-feedback")
public class InternInterviewFeedbackController {

    private final InternInterviewFeedbackService feedbackService;

    public InternInterviewFeedbackController(InternInterviewFeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @GetMapping
    public List<InternCandidateFeedbackResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID applicationId) {
        return feedbackService.listPublished(currentUserId(jwt), applicationId);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
