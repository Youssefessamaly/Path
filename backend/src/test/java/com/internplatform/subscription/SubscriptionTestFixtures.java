package com.internplatform.subscription;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Shared test helper for granting a user a PATH Plus entitlement without going through the
 * real admin grant endpoint — every later phase (PATH Connect, Interview Feedback, Plus
 * intelligence) that needs to test an entitlement-gated endpoint should call this rather than
 * constructing a UserSubscription inline, so the fixture shape stays in one place.
 */
public final class SubscriptionTestFixtures {

    private SubscriptionTestFixtures() {
    }

    public static UserSubscription grantActiveSandboxSubscription(UserSubscriptionRepository repository, UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return repository.saveAndFlush(new UserSubscription(
                userId,
                SubscriptionPlatform.SANDBOX_MANUAL,
                "com.path.plus.monthly",
                null,
                SubscriptionStatus.ACTIVE,
                SubscriptionEnvironment.SANDBOX,
                now,
                now.plusDays(30),
                false
        ));
    }

    public static UserSubscription grantExpiredSandboxSubscription(UserSubscriptionRepository repository, UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UserSubscription subscription = new UserSubscription(
                userId,
                SubscriptionPlatform.SANDBOX_MANUAL,
                "com.path.plus.monthly",
                null,
                SubscriptionStatus.ACTIVE,
                SubscriptionEnvironment.SANDBOX,
                now.minusDays(60),
                now.minusDays(30),
                false
        );
        subscription.expire();
        return repository.saveAndFlush(subscription);
    }
}
