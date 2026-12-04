package com.internplatform.plus.cv;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CvAnalysisRepository extends JpaRepository<CvAnalysis, UUID> {

    Optional<CvAnalysis> findFirstByInternProfileIdOrderByCreatedAtDesc(UUID internProfileId);
}
