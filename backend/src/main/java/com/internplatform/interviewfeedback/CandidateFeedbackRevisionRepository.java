package com.internplatform.interviewfeedback;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CandidateFeedbackRevisionRepository extends JpaRepository<CandidateFeedbackRevision, UUID> {

    List<CandidateFeedbackRevision> findAllByCandidateFeedbackIdOrderByEditedAtDesc(UUID candidateFeedbackId);
}
