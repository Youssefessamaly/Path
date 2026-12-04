package com.internplatform.plus.fit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InternshipFitRepository extends JpaRepository<InternshipFitAnalysis, UUID> {

    Optional<InternshipFitAnalysis> findByInternProfileIdAndInternshipId(UUID internProfileId, UUID internshipId);

    /** Used by roadmap.RoadmapService to surface missing-skill gaps from every internship a
     *  fit analysis has already been computed for. */
    List<InternshipFitAnalysis> findAllByInternProfileId(UUID internProfileId);
}
