package com.internplatform.pathconnect;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        UUID representativeId,
        ReportReason reason,
        ReportStatus status,
        OffsetDateTime createdAt
) {
}
