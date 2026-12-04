package com.internplatform.admin.pathconnect;

import com.internplatform.pathconnect.ReportReason;
import com.internplatform.pathconnect.ReportStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminPathConnectReportResponse(
        UUID id,
        String reporterEmail,
        UUID representativeId,
        String representativeDisplayName,
        String companyName,
        UUID requestId,
        ReportReason reason,
        String details,
        ReportStatus status,
        String reviewedByAdminEmail,
        OffsetDateTime reviewedAt,
        String resolutionNote,
        OffsetDateTime createdAt
) {
}
