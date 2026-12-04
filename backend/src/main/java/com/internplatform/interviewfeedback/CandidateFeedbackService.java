package com.internplatform.interviewfeedback;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Any active, approved company member may draft/submit; only the OWNER may approve/publish —
 * there is no "approver" role concept today (see CompanyAccessResolver), so this uses the one
 * distinction that already exists rather than inventing a new one.
 */
@Service
public class CandidateFeedbackService {

    private final CandidateFeedbackRepository feedbackRepository;
    private final InterviewSessionRepository sessionRepository;
    private final CompanyAccessResolver companyAccessResolver;

    public CandidateFeedbackService(
            CandidateFeedbackRepository feedbackRepository,
            InterviewSessionRepository sessionRepository,
            CompanyAccessResolver companyAccessResolver
    ) {
        this.feedbackRepository = feedbackRepository;
        this.sessionRepository = sessionRepository;
        this.companyAccessResolver = companyAccessResolver;
    }

    @Transactional(readOnly = true)
    public CandidateFeedbackResponse get(UUID userId, UUID sessionId) {
        InterviewSession session = requireOwnedSession(companyAccessResolver.requireActiveMember(userId), sessionId);
        return feedbackRepository.findBySessionId(session.getId())
                .map(CandidateFeedbackResponse::from)
                .orElseGet(() -> new CandidateFeedbackResponse(session.getId(), FeedbackStatus.DRAFT, null, null, null, null, null, null));
    }

    @Transactional
    public CandidateFeedbackResponse editDraft(UUID userId, UUID sessionId, EditCandidateFeedbackRequest request) {
        InterviewSession session = requireOwnedSession(companyAccessResolver.requireActiveMember(userId), sessionId);
        CandidateFeedback feedback = feedbackRepository.findBySessionId(session.getId())
                .orElseGet(() -> new CandidateFeedback(session.getId()));

        if (feedback.getStatus() == FeedbackStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This feedback is already published — edit it through the publish-time edit endpoint instead");
        }

        feedback.editBeforePublish(request.strengths(), request.growthAreas(), request.summary());
        return CandidateFeedbackResponse.from(feedbackRepository.saveAndFlush(feedback));
    }

    @Transactional
    public CandidateFeedbackResponse submitForApproval(UUID userId, UUID sessionId) {
        CandidateFeedback feedback = requireOwnedFeedback(companyAccessResolver.requireActiveMember(userId), sessionId);
        if (feedback.getStatus() != FeedbackStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft feedback can be submitted for approval");
        }
        feedback.submitForApproval();
        return CandidateFeedbackResponse.from(feedbackRepository.saveAndFlush(feedback));
    }

    @Transactional
    public CandidateFeedbackResponse approve(UUID userId, UUID sessionId) {
        CompanyContext context = companyAccessResolver.requireOwner(userId);
        CandidateFeedback feedback = requireOwnedFeedback(context, sessionId);
        if (feedback.getStatus() != FeedbackStatus.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only feedback pending approval can be approved");
        }
        feedback.approve(userId, OffsetDateTime.now(ZoneOffset.UTC));
        return CandidateFeedbackResponse.from(feedbackRepository.saveAndFlush(feedback));
    }

    @Transactional
    public CandidateFeedbackResponse publish(UUID userId, UUID sessionId) {
        CompanyContext context = companyAccessResolver.requireOwner(userId);
        CandidateFeedback feedback = requireOwnedFeedback(context, sessionId);
        if (feedback.getStatus() != FeedbackStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only approved feedback can be published");
        }
        feedback.publish(OffsetDateTime.now(ZoneOffset.UTC));
        return CandidateFeedbackResponse.from(feedbackRepository.saveAndFlush(feedback));
    }

    private InterviewSession requireOwnedSession(CompanyContext context, UUID sessionId) {
        return sessionRepository.findByIdAndCompanyProfileId(sessionId, context.companyProfileId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview session not found"));
    }

    private CandidateFeedback requireOwnedFeedback(CompanyContext context, UUID sessionId) {
        InterviewSession session = requireOwnedSession(context, sessionId);
        return feedbackRepository.findBySessionId(session.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No draft feedback exists for this session yet"));
    }
}
