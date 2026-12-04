package com.internplatform.plus.roadmap;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RoadmapItemResponse(
        UUID id,
        UUID skillId,
        String title,
        String description,
        RoadmapSourceType sourceType,
        UUID sourceReferenceId,
        RoadmapItemStatus status,
        OffsetDateTime createdAt
) {

    static RoadmapItemResponse from(RoadmapItem item) {
        return new RoadmapItemResponse(item.getId(), item.getSkillId(), item.getTitle(), item.getDescription(),
                item.getSourceType(), item.getSourceReferenceId(), item.getStatus(), item.getCreatedAt());
    }
}
