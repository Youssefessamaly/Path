package com.internplatform.admin.moderation;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ModerationFlagResponse(
        UUID id,
        ModerationTargetType targetType,
        UUID targetId,
        String targetLabel,
        UUID raisedByAdminId,
        String raisedByAdminEmail,
        String note,
        ModerationFlagStatus status,
        UUID resolvedByAdminId,
        String resolvedByAdminEmail,
        OffsetDateTime resolvedAt,
        String resolutionNote,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
