package com.internplatform.interviewfeedback;

import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Free for every intern — no entitlement check. Only ever returns PUBLISHED CandidateFeedback
 * rows, and only the candidate-facing fields (InternCandidateFeedbackResponse) — never
 * InterviewAssessment's internal notes, never a DRAFT/PENDING_APPROVAL/APPROVED-but-unpublished
 * row. Plus-only coaching built on top of released feedback lives in com.internplatform.plus,
 * a later phase, and reads this same published content read-only.
 */
@Service
public class InternInterviewFeedbackService {

    private final InternProfileRepository internProfileRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final InterviewSessionRepository sessionRepository;
    private final CandidateFeedbackRepository feedbackRepository;

    public InternInterviewFeedbackService(
            InternProfileRepository internProfileRepository,
            InternshipApplicationRepository applicationRepository,
            InterviewSessionRepository sessionRepository,
            CandidateFeedbackRepository feedbackRepository
    ) {
        this.internProfileRepository = internProfileRepository;
        this.applicationRepository = applicationRepository;
        this.sessionRepository = sessionRepository;
        this.feedbackRepository = feedbackRepository;
    }

    @Transactional(readOnly = true)
    public List<InternCandidateFeedbackResponse> listPublished(UUID userId, UUID applicationId) {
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
