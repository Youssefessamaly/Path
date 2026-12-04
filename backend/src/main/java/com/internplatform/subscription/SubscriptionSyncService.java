package com.internplatform.subscription;

import com.internplatform.subscription.apple.AppStoreServerApiClient;
import com.internplatform.subscription.apple.AppleTransactionStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

/**
 * Lets a client proactively ask "what's my latest status?" for a specific transaction — covers
 * purchase restoration, and closes the gap between a purchase completing on-device and its
 * webhook arriving. Unlike AppleNotificationProcessor, the caller's identity is already known
 * (the authenticated intern), so there is no appAccountToken ambiguity here.
 */
@Service
public class SubscriptionSyncService {

    private final AppStoreServerApiClient appStoreServerApiClient;
    private final UserSubscriptionRepository subscriptionRepository;
    private final EntitlementService entitlementService;

    public SubscriptionSyncService(
            AppStoreServerApiClient appStoreServerApiClient,
            UserSubscriptionRepository subscriptionRepository,
            EntitlementService entitlementService
    ) {
        this.appStoreServerApiClient = appStoreServerApiClient;
        this.subscriptionRepository = subscriptionRepository;
        this.entitlementService = entitlementService;
    }

    @Transactional
    public EntitlementContext sync(UUID userId, String originalTransactionId) {
        Optional<AppleTransactionStatus> remoteStatus =
                appStoreServerApiClient.fetchLatestTransactionStatus(originalTransactionId);

        remoteStatus.ifPresent(status -> applyRemoteStatus(userId, status));

        return entitlementService.resolveEntitlement(userId);
    }

    private void applyRemoteStatus(UUID userId, AppleTransactionStatus status) {
        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, status.originalTransactionId())
                .orElseGet(() -> new UserSubscription(
                        userId,
                        SubscriptionPlatform.APPLE_APP_STORE,
                        "unknown",
                        status.originalTransactionId(),
                        SubscriptionStatus.EXPIRED,
                        SubscriptionEnvironment.SANDBOX,
                        OffsetDateTime.now(ZoneOffset.UTC),
                        OffsetDateTime.now(ZoneOffset.UTC),
                        status.autoRenewStatus()
                ));

        if (status.active()) {
            subscription.renew(OffsetDateTime.now(ZoneOffset.UTC), status.expiresAt(), status.autoRenewStatus());
        } else {
            subscription.expire();
        }
        subscriptionRepository.saveAndFlush(subscription);
    }
}
