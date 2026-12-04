package com.internplatform.subscription;

import java.time.OffsetDateTime;

/**
 * status is null when the user has never had any subscription row at all, distinguishing
 * "never subscribed" from "subscribed but EXPIRED/REVOKED" for UI copy (e.g. "Try PATH Plus"
 * vs. "Your PATH Plus subscription has ended").
 */
public record EntitlementContext(
        boolean active,
        SubscriptionStatus status,
        OffsetDateTime currentPeriodEnd,
        OffsetDateTime gracePeriodEnd
) {

    static EntitlementContext none() {
        return new EntitlementContext(false, null, null, null);
    }

    static EntitlementContext fromSubscription(UserSubscription subscription) {
        boolean active = subscription.getStatus() == SubscriptionStatus.ACTIVE
                || subscription.getStatus() == SubscriptionStatus.GRACE;
        return new EntitlementContext(
                active,
                subscription.getStatus(),
                subscription.getCurrentPeriodEnd(),
                subscription.getGracePeriodEnd()
        );
    }
}
