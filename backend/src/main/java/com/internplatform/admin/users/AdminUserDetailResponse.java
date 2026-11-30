package com.internplatform.admin.users;

import java.time.OffsetDateTime;
import java.util.UUID;

/** At most one of internProfile/companyProfile is non-null, matching the user's role — an
 *  ADMIN user has neither. */
public record AdminUserDetailResponse(
        UUID id,
        String email,
        String role,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        LinkedInternProfile internProfile,
        LinkedCompanyProfile companyProfile
) {

    public record LinkedInternProfile(
            UUID id,
            String firstName,
            String lastName,
            String phoneNumber,
            String institutionName,
            String academicLevel,
            String major
    ) {
    }

    public record LinkedCompanyProfile(
            UUID id,
            String companyName,
            String industry,
            String approvalStatus,
            boolean onboardingCompleted
    ) {
    }
}
