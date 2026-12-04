package com.internplatform.interviewfeedback;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/company/applications/{applicationId}/interview-sessions")
public class CompanyInterviewSessionController {

    private final InterviewSessionService sessionService;

    public CompanyInterviewSessionController(InterviewSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewSessionResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID applicationId,
            @Valid @RequestBody CreateInterviewSessionRequest request
    ) {
        return sessionService.create(currentUserId(jwt), applicationId, request);
    }

    @GetMapping
    public List<InterviewSessionResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID applicationId) {
        return sessionService.listForApplication(currentUserId(jwt), applicationId);
    }

    @PatchMapping("/{sessionId}/mark-conducted")
    public InterviewSessionResponse markConducted(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID applicationId,
            @PathVariable UUID sessionId
    ) {
        return sessionService.markConducted(currentUserId(jwt), sessionId);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
