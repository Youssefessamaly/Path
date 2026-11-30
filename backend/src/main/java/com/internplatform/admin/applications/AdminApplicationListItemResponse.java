package com.internplatform.admin.applications;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminApplicationListItemResponse(
        UUID id,
        UUID internshipId,
        String internshipTitle,
        UUID companyProfileId,
        String companyName,
        UUID internProfileId,
        String applicantName,
        String applicantEmail,
        String status,
        OffsetDateTime appliedAt
) {
}
