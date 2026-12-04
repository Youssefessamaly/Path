package com.internplatform.pathconnect;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Used for a representative's own inbox — intentionally exposes only the intern's name (if
 *  their profile has one set), never their email or other contact details; this stays a
 *  structured, asynchronous exchange, not a channel for either side to reach the other
 *  directly outside PATH. */
public record RepresentativeInboxRequestResponse(
        UUID id,
        UUID internUserId,
        String internDisplayName,
        RequestStatus status,
        String message,
        String responseMessage,
        OffsetDateTime respondedAt,
        OffsetDateTime createdAt
) {
}
