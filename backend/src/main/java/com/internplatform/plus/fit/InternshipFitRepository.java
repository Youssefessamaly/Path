package com.internplatform.plus.fit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InternshipFitRepository extends JpaRepository<InternshipFitAnalysis, UUID> {

    Optional<InternshipFitAnalysis> findByInternProfileIdAndInternshipId(UUID internProfileId, UUID internshipId);
}
