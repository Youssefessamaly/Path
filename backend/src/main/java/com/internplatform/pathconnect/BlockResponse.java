package com.internplatform.pathconnect;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BlockResponse(
        UUID representativeId,
        String companyName,
        String displayName,
        OffsetDateTime createdAt
) {
}
