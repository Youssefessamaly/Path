package com.internplatform.admin.companies;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Deliberately omits photoStorageKey: an admin UI should never receive a raw R2 object key to
 * use directly against storage (see Platform rule against bypassing backend-mediated file
 * access). Rendering the company's logo, once needed, belongs behind a dedicated backend
 * endpoint that resolves a short-lived URL — not implemented in this increment.
 */
public record AdminCompanyDetailResponse(
        UUID companyProfileId,
        UUID userId,
        String companyName,
        String email,
        String industry,
        String companySize,
        String location,
        String website,
        String description,
        String contactName,
        String contactPhone,
        String approvalStatus,
        boolean onboardingCompleted,
        OffsetDateTime onboardingCompletedAt,
        OffsetDateTime approvalReviewedAt,
        long internshipCount,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
