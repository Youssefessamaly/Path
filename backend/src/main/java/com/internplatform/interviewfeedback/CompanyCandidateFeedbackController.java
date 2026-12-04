package com.internplatform.interviewfeedback;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** draft/submit: any active, approved company member. approve/publish: OWNER only — see
 *  CandidateFeedbackService's Javadoc. */
@RestController
@RequestMapping("/api/v1/company/interview-sessions/{sessionId}/candidate-feedback")
public class CompanyCandidateFeedbackController {

    private final CandidateFeedbackService feedbackService;

    public CompanyCandidateFeedbackController(CandidateFeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @GetMapping
    public CandidateFeedbackResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return feedbackService.get(currentUserId(jwt), sessionId);
    }

    @PutMapping
    public CandidateFeedbackResponse editDraft(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID sessionId,
            @Valid @RequestBody EditCandidateFeedbackRequest request
    ) {
        return feedbackService.editDraft(currentUserId(jwt), sessionId, request);
    }

    @PatchMapping("/submit")
    public CandidateFeedbackResponse submit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return feedbackService.submitForApproval(currentUserId(jwt), sessionId);
    }

    @PatchMapping("/approve")
    public CandidateFeedbackResponse approve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return feedbackService.approve(currentUserId(jwt), sessionId);
    }

    @PatchMapping("/publish")
    public CandidateFeedbackResponse publish(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return feedbackService.publish(currentUserId(jwt), sessionId);
    }

    /** OWNER-only edit of already-published content — see
     *  CandidateFeedbackService.editAfterPublish. */
    @PutMapping("/published")
    public CandidateFeedbackResponse editAfterPublish(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID sessionId,
            @Valid @RequestBody EditCandidateFeedbackRequest request
    ) {
        return feedbackService.editAfterPublish(currentUserId(jwt), sessionId, request);
    }

    @GetMapping("/revisions")
    public List<CandidateFeedbackRevisionResponse> listRevisions(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return feedbackService.listRevisions(currentUserId(jwt), sessionId);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
