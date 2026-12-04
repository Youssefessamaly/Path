package com.internplatform.pathconnect;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RepresentativeResponse(
        UUID id,
        UUID companyProfileId,
        UUID userId,
        String email,
        RepresentativeStatus status,
        String displayName,
        String title,
        String bio,
        OffsetDateTime acceptedAt,
        OffsetDateTime createdAt
) {
}
