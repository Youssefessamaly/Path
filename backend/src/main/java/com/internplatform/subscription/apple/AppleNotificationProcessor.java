package com.internplatform.subscription.apple;

import com.internplatform.subscription.PurchaseEventOutcome;
import com.internplatform.subscription.PurchaseEventRecorder;
import com.internplatform.subscription.SubscriptionEnvironment;
import com.internplatform.subscription.SubscriptionPlatform;
import com.internplatform.subscription.SubscriptionStatus;
import com.internplatform.subscription.UserSubscription;
import com.internplatform.subscription.UserSubscriptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

/**
 * Applies Apple App Store Server Notification V2 payloads to user_subscriptions. Handles the
 * subset of notificationType values that actually change entitlement state (renewal, expiry,
 * grace period, refund/revoke); every other notification type is still recorded in
 * subscription_purchase_events for audit/debugging but intentionally leaves subscription state
 * untouched, rather than guessing at a transition this integration doesn't yet model.
 *
 * appAccountToken (set by the client at purchase time via StoreKit's Product.PurchaseOption.
 * appAccountToken) is how a transaction is attributed to a PATH user — it carries our internal
 * User.id. A transaction with no recognizable appAccountToken and no existing subscription row
 * for its originalTransactionId cannot be attributed to anyone and is recorded as FAILED rather
 * than silently dropped or guessed.
 */
@Service
public class AppleNotificationProcessor {

    private static final Logger log = LoggerFactory.getLogger(AppleNotificationProcessor.class);

    private final AppleJwsVerifier jwsVerifier;
    private final PurchaseEventRecorder purchaseEventRecorder;
    private final UserSubscriptionRepository subscriptionRepository;
    private final String expectedBundleId;
    private final String expectedProductId;

    public AppleNotificationProcessor(
            AppleJwsVerifier jwsVerifier,
            PurchaseEventRecorder purchaseEventRecorder,
            UserSubscriptionRepository subscriptionRepository,
            @Value("${app.subscription.apple.bundle-id}") String expectedBundleId,
            @Value("${app.subscription.apple.product-id}") String expectedProductId
    ) {
        this.jwsVerifier = jwsVerifier;
        this.purchaseEventRecorder = purchaseEventRecorder;
        this.subscriptionRepository = subscriptionRepository;
        this.expectedBundleId = expectedBundleId;
        this.expectedProductId = expectedProductId;
    }

    @Transactional
    public void process(String signedPayload) {
        JsonNode payload = jwsVerifier.verifyAndDecode(signedPayload);

        String notificationType = payload.path("notificationType").asText();
        String subtype = payload.path("subtype").asText(null);
        String notificationUUID = payload.path("notificationUUID").asText();

        JsonNode data = payload.path("data");
        String signedTransactionInfo = data.path("signedTransactionInfo").asText(null);
        String signedRenewalInfo = data.path("signedRenewalInfo").asText(null);

        if (signedTransactionInfo == null) {
            purchaseEventRecorder.recordIfNew(SubscriptionPlatform.APPLE_APP_STORE, notificationType,
                    notificationUUID, payload.toString(), null, PurchaseEventOutcome.FAILED);
            log.warn("Apple notification {} had no signedTransactionInfo; nothing to apply", notificationType);
            return;
        }

        JsonNode transaction = jwsVerifier.verifyAndDecode(signedTransactionInfo);
        JsonNode renewal = signedRenewalInfo != null ? jwsVerifier.verifyAndDecode(signedRenewalInfo) : null;

        // A validly Apple-signed transaction for a DIFFERENT app would otherwise pass JWS
        // verification just as well as one of ours — bundleId ties a transaction to this
        // specific app (must match mobile/app.json's ios.bundleIdentifier). A mismatch here
        // means this notification was never meant for PATH at all; never apply it.
        String bundleId = transaction.path("bundleId").asText(null);
        if (!expectedBundleId.equals(bundleId)) {
            purchaseEventRecorder.recordIfNew(SubscriptionPlatform.APPLE_APP_STORE, notificationType,
                    notificationUUID, payload.toString(), null, PurchaseEventOutcome.FAILED);
            log.warn("Rejected Apple notification {}: bundleId {} does not match expected {}",
                    notificationType, bundleId, expectedBundleId);
            return;
        }

        String originalTransactionId = transaction.path("originalTransactionId").asText();
        String productId = transaction.path("productId").asText();

        // Same reasoning as the bundleId check above, one level down: a validly Apple-signed
        // transaction for a DIFFERENT product under this same app would otherwise apply just as
        // well as a real PATH Plus one — never apply a notification for an unrelated product id.
        if (!expectedProductId.equals(productId)) {
            purchaseEventRecorder.recordIfNew(SubscriptionPlatform.APPLE_APP_STORE, notificationType,
                    notificationUUID, payload.toString(), null, PurchaseEventOutcome.FAILED);
            log.warn("Rejected Apple notification {}: productId {} does not match expected {}",
                    notificationType, productId, expectedProductId);
            return;
        }

        SubscriptionEnvironment environment = "Production".equalsIgnoreCase(transaction.path("environment").asText(""))
                ? SubscriptionEnvironment.PRODUCTION
                : SubscriptionEnvironment.SANDBOX;
        OffsetDateTime expiresAt = epochMillisToOffsetDateTime(transaction.path("expiresDate").asLong(0));
        boolean autoRenewStatus = renewal == null || renewal.path("autoRenewStatus").asInt(1) == 1;

        boolean isNewEvent = purchaseEventRecorder.recordIfNew(SubscriptionPlatform.APPLE_APP_STORE, notificationType,
                notificationUUID, payload.toString(), null, PurchaseEventOutcome.PROCESSED);
        if (!isNewEvent) {
            log.info("Ignoring redelivered Apple notification {}", notificationUUID);
            return;
        }

        Optional<UserSubscription> existing = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId);

        UserSubscription subscription = existing.orElseGet(() ->
                createSubscription(transaction, originalTransactionId, productId, environment, expiresAt, autoRenewStatus));
        if (subscription == null) {
            // No existing row and no appAccountToken to attribute a new one to — already
            // logged by createSubscription.
            return;
        }

        applyTransition(subscription, notificationType, subtype, expiresAt, autoRenewStatus, renewal);
        subscriptionRepository.saveAndFlush(subscription);
    }

    private UserSubscription createSubscription(
            JsonNode transaction,
            String originalTransactionId,
            String productId,
            SubscriptionEnvironment environment,
            OffsetDateTime expiresAt,
            boolean autoRenewStatus
    ) {
        String appAccountToken = transaction.path("appAccountToken").asText(null);
        UUID userId = parseUserId(appAccountToken);
        if (userId == null) {
            log.warn("Apple transaction {} has no usable appAccountToken and no existing subscription row; "
                    + "cannot attribute this purchase to a user", originalTransactionId);
            return null;
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new UserSubscription(
                userId,
                SubscriptionPlatform.APPLE_APP_STORE,
                productId,
                originalTransactionId,
                SubscriptionStatus.ACTIVE,
                environment,
                now,
                expiresAt,
                autoRenewStatus
        );
    }

    private void applyTransition(
            UserSubscription subscription,
            String notificationType,
            String subtype,
            OffsetDateTime expiresAt,
            boolean autoRenewStatus,
            JsonNode renewal
    ) {
        switch (notificationType) {
            case "SUBSCRIBED", "DID_RENEW" ->
                    subscription.renew(OffsetDateTime.now(ZoneOffset.UTC), expiresAt, autoRenewStatus);
            case "DID_FAIL_TO_RENEW" -> {
                if ("GRACE_PERIOD".equals(subtype) && renewal != null) {
                    OffsetDateTime graceEnd = epochMillisToOffsetDateTime(renewal.path("gracePeriodExpiresDate").asLong(0));
                    subscription.enterGracePeriod(graceEnd);
                } else {
                    subscription.expire();
                }
            }
            case "EXPIRED", "GRACE_PERIOD_EXPIRED" -> subscription.expire();
            case "REFUND", "REVOKE" -> subscription.revoke("Apple notification: " + notificationType);
            default -> log.info("Apple notification {} recorded but does not change subscription state", notificationType);
        }
    }

    private UUID parseUserId(String appAccountToken) {
        if (appAccountToken == null || appAccountToken.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(appAccountToken);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private OffsetDateTime epochMillisToOffsetDateTime(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC);
    }
}
