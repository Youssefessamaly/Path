package com.internplatform.interviewfeedback;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Any active, approved company member may record a session (same bar as the rest of the
 * applicant surface — see CompanyApplicationController) — recording interviews isn't an
 * owner-only action. Company ownership of the target application is re-checked on every call
 * via InternshipApplicationRepository.findByIdAndCompanyProfileId, the same
 * not-found-not-forbidden pattern the rest of the company application surface already uses.
 */
@Service
public class InterviewSessionService {

    private final InterviewSessionRepository sessionRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final CompanyAccessResolver companyAccessResolver;

    public InterviewSessionService(
            InterviewSessionRepository sessionRepository,
            InternshipApplicationRepository applicationRepository,
            CompanyAccessResolver companyAccessResolver
    ) {
        this.sessionRepository = sessionRepository;
        this.applicationRepository = applicationRepository;
        this.companyAccessResolver = companyAccessResolver;
    }

    @Transactional
    public InterviewSessionResponse create(UUID userId, UUID applicationId, CreateInterviewSessionRequest request) {
        CompanyContext context = companyAccessResolver.requireActiveMember(userId);
        requireOwnedApplication(context, applicationId);

        InterviewSession session = new InterviewSession(
                applicationId, context.companyProfileId(), request.interviewerUserId(),
                request.stageId(), request.scheduledAt(), userId);
        return InterviewSessionResponse.from(sessionRepository.saveAndFlush(session));
    }

    @Transactional(readOnly = true)
    public List<InterviewSessionResponse> listForApplication(UUID userId, UUID applicationId) {
        CompanyContext context = companyAccessResolver.requireActiveMember(userId);
        requireOwnedApplication(context, applicationId);

        return sessionRepository.findAllByApplicationIdOrderByScheduledAtDesc(applicationId).stream()
                .filter(session -> session.getCompanyProfileId().equals(context.companyProfileId()))
                .map(InterviewSessionResponse::from)
                .toList();
    }

    @Transactional
    public InterviewSessionResponse markConducted(UUID userId, UUID sessionId) {
        CompanyContext context = companyAccessResolver.requireActiveMember(userId);
        InterviewSession session = sessionRepository.findByIdAndCompanyProfileId(sessionId, context.companyProfileId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview session not found"));

        session.markConducted(OffsetDateTime.now(ZoneOffset.UTC));
        return InterviewSessionResponse.from(sessionRepository.saveAndFlush(session));
    }

    private InternshipApplication requireOwnedApplication(CompanyContext context, UUID applicationId) {
        return applicationRepository.findByIdAndCompanyProfileId(applicationId, context.companyProfileId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }
}
