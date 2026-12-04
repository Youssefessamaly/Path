package com.internplatform.interviewfeedback;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/** Internal-only data — see InterviewAssessment's Javadoc. Any active, approved company member
 *  may write/read it, same bar as sessions; there is no separate "approval" concept for
 *  internal notes the way there is for candidate-facing feedback. */
@Service
public class InterviewAssessmentService {

    private final InterviewAssessmentRepository assessmentRepository;
    private final InterviewSessionRepository sessionRepository;
    private final CompanyAccessResolver companyAccessResolver;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public InterviewAssessmentService(
            InterviewAssessmentRepository assessmentRepository,
            InterviewSessionRepository sessionRepository,
            CompanyAccessResolver companyAccessResolver
    ) {
        this.assessmentRepository = assessmentRepository;
        this.sessionRepository = sessionRepository;
        this.companyAccessResolver = companyAccessResolver;
    }

    @Transactional
    public AssessmentResponse upsert(UUID userId, UUID sessionId, UpdateAssessmentRequest request) {
        InterviewSession session = requireOwnedSession(userId, sessionId);

        InterviewAssessment assessment = assessmentRepository.findBySessionId(session.getId())
                .orElseGet(() -> new InterviewAssessment(session.getId()));
        assessment.update(request.overallRating(), toJson(request.structuredScores()), request.internalNotes());

        return AssessmentResponse.from(assessmentRepository.saveAndFlush(assessment));
    }

    @Transactional(readOnly = true)
    public AssessmentResponse get(UUID userId, UUID sessionId) {
        InterviewSession session = requireOwnedSession(userId, sessionId);
        return assessmentRepository.findBySessionId(session.getId())
                .map(AssessmentResponse::from)
                .orElseGet(() -> new AssessmentResponse(session.getId(), null, null, null));
    }

    private InterviewSession requireOwnedSession(UUID userId, UUID sessionId) {
        CompanyContext context = companyAccessResolver.requireActiveMember(userId);
        return sessionRepository.findByIdAndCompanyProfileId(sessionId, context.companyProfileId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview session not found"));
    }

    private String toJson(Map<String, Object> structuredScores) {
        if (structuredScores == null || structuredScores.isEmpty()) {
            return null;
        }
        return objectMapper.writeValueAsString(structuredScores);
    }
}
