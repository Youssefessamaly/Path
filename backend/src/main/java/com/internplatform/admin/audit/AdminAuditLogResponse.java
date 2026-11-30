package com.internplatform.admin.audit;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Read-side projection of an AdminAuditLog row, with the acting admin's email resolved for
 *  display — never the admin's id alone, which would force the UI to do its own lookup. */
public record AdminAuditLogResponse(
        UUID id,
        UUID adminUserId,
        String adminEmail,
        String action,
        String targetType,
        UUID targetId,
        AdminAuditOutcome outcome,
        String metadataJson,
        OffsetDateTime createdAt
) {
}
