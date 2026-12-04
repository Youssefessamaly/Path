package com.internplatform.pathconnect;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Used for the student's own view of a request — includes the representative's public
 *  directory info (name/company) but never the representative's personal contact details. */
public record ConnectRequestResponse(
        UUID id,
        UUID representativeId,
        String representativeDisplayName,
        String companyName,
        RequestStatus status,
        String message,
        String responseMessage,
        OffsetDateTime respondedAt,
        OffsetDateTime createdAt
) {
}
