package com.internplatform.interviewfeedback;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Internal-only — never exposed outside the company portal. See InterviewAssessment's
 *  Javadoc. */
@RestController
@RequestMapping("/api/v1/company/interview-sessions/{sessionId}/assessment")
public class CompanyInterviewAssessmentController {

    private final InterviewAssessmentService assessmentService;

    public CompanyInterviewAssessmentController(InterviewAssessmentService assessmentService) {
        this.assessmentService = assessmentService;
    }

    @GetMapping
    public AssessmentResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return assessmentService.get(currentUserId(jwt), sessionId);
    }

    @PutMapping
    public AssessmentResponse upsert(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID sessionId,
            @Valid @RequestBody UpdateAssessmentRequest request
    ) {
        return assessmentService.upsert(currentUserId(jwt), sessionId, request);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
