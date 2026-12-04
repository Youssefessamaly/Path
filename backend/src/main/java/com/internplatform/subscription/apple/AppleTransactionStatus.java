package com.internplatform.subscription.apple;

import java.time.OffsetDateTime;

public record AppleTransactionStatus(
        String originalTransactionId,
        boolean active,
        OffsetDateTime expiresAt,
        boolean autoRenewStatus
) {
}
