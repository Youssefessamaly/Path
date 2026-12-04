package com.internplatform.interviewfeedback;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InterviewSessionRepository extends JpaRepository<InterviewSession, UUID> {

    List<InterviewSession> findAllByApplicationIdOrderByScheduledAtDesc(UUID applicationId);

    Optional<InterviewSession> findByIdAndCompanyProfileId(UUID id, UUID companyProfileId);
}
