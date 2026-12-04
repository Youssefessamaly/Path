package com.internplatform.interviewfeedback;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InterviewAssessmentRepository extends JpaRepository<InterviewAssessment, UUID> {

    Optional<InterviewAssessment> findBySessionId(UUID sessionId);
}
