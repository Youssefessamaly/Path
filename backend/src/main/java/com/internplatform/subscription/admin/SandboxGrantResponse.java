package com.internplatform.subscription.admin;

import com.internplatform.subscription.SubscriptionStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SandboxGrantResponse(
        UUID subscriptionId,
        UUID userId,
        SubscriptionStatus status,
        OffsetDateTime currentPeriodEnd
) {
}
