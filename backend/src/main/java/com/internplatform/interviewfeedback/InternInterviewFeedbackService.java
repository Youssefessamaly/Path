package com.internplatform.interviewfeedback;

import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * PATH Plus-gated (EntitlementService.requireActive) — detailed interview outcomes/feedback
 * are a premium feature; only APPLIED/ACCEPTED/REJECTED application status stays free (see
 * InternshipApplicationController, untouched by this gate). Only ever returns PUBLISHED
 * CandidateFeedback rows, and only the candidate-facing fields (InternCandidateFeedbackResponse)
 * — never InterviewAssessment's internal notes, never a DRAFT/PENDING_APPROVAL/
 * APPROVED-but-unpublished row, regardless of the caller's subscription status. Plus-only
 * coaching built on top of released feedback lives in com.internplatform.plus and reads this
 * same published content read-only (already separately Plus-gated there).
 */
@Service
public class InternInterviewFeedbackService {

    private final InternProfileRepository internProfileRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final InterviewSessionRepository sessionRepository;
    private final CandidateFeedbackRepository feedbackRepository;
    private final EntitlementService entitlementService;

    public InternInterviewFeedbackService(
            InternProfileRepository internProfileRepository,
            InternshipApplicationRepository applicationRepository,
            InterviewSessionRepository sessionRepository,
            CandidateFeedbackRepository feedbackRepository,
            EntitlementService entitlementService
    ) {
        this.internProfileRepository = internProfileRepository;
        this.applicationRepository = applicationRepository;
        this.sessionRepository = sessionRepository;
        this.feedbackRepository = feedbackRepository;
        this.entitlementService = entitlementService;
    }

    @Transactional(readOnly = true)
    public List<InternCandidateFeedbackResponse> listPublished(UUID userId, UUID applicationId) {
        entitlementService.requireActive(userId);

        InternProfile profile = internProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"));
        InternshipApplication application = applicationRepository.findByIdAndInternProfileId(applicationId, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));

        return sessionRepository.findAllByApplicationIdOrderByScheduledAtDesc(application.getId()).stream()
                .flatMap(session -> feedbackRepository.findBySessionId(session.getId()).stream())
                .filter(feedback -> feedback.getStatus() == FeedbackStatus.PUBLISHED)
                .map(InternCandidateFeedbackResponse::from)
                .toList();
    }
}
