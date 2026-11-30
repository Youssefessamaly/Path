package com.internplatform.admin.companies;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminCompanyListItemResponse(
        UUID companyProfileId,
        UUID userId,
        String companyName,
        String email,
        String industry,
        String approvalStatus,
        boolean onboardingCompleted,
        OffsetDateTime createdAt
) {
}
