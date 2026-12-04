package com.internplatform.interviewfeedback;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CandidateFeedbackRepository extends JpaRepository<CandidateFeedback, UUID> {

    Optional<CandidateFeedback> findBySessionId(UUID sessionId);
}
