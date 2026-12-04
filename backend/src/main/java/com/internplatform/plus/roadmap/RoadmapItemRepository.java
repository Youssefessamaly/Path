package com.internplatform.plus.roadmap;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoadmapItemRepository extends JpaRepository<RoadmapItem, UUID> {

    List<RoadmapItem> findAllByInternProfileIdOrderByCreatedAtDesc(UUID internProfileId);

    Optional<RoadmapItem> findByIdAndInternProfileId(UUID id, UUID internProfileId);

    /** The dedup key for refresh(): never create a second item for the same underlying gap.
     *  Spring Data generates "IS NULL" for a null skillId/sourceReferenceId, so this works
     *  correctly for CV_GAP rows (sourceReferenceId always null). */
    boolean existsByInternProfileIdAndSourceTypeAndSkillIdAndSourceReferenceId(
            UUID internProfileId, RoadmapSourceType sourceType, UUID skillId, UUID sourceReferenceId);
}
