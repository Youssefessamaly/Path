package com.internplatform.subscription.apple;

import com.internplatform.subscription.EntitlementContext;
import com.internplatform.subscription.EntitlementService;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

/**
 * Lets the AUTHENTICATED client confirm its own just-completed (or restored) StoreKit 2
 * purchase immediately, rather than waiting an indeterminate amount of time for Apple's Server
 * Notification webhook to arrive (see AppleNotificationProcessor, which still independently
 * applies the same transaction when its webhook does land — both paths converge on the same
 * user_subscriptions row via the unique (platform, original_transaction_id) index, so whichever
 * arrives first wins and the other is a safe idempotent no-op).
 *
 * Trust model: nothing from the request body is trusted directly. The signed transaction is
 * verified independently (AppleJwsVerifier) and then cross-checked against the AUTHENTICATED
 * caller's own user id via the transaction's own appAccountToken — set by the mobile client at
 * purchase time via StoreKit's Product.PurchaseOption.appAccountToken, carrying our internal
 * User.id. A transaction whose appAccountToken doesn't match the caller, or whose
 * originalTransactionId already belongs to a different PATH user, is never attributed to this
 * caller automatically — see confirm() for both checks. This is what prevents one purchase
 * being used to grant PATH Plus to more than one account, and prevents a user replaying
 * someone else's transaction JWS against their own account.
 */
@Service
public class ApplePurchaseConfirmationService {

    private static final Logger log = LoggerFactory.getLogger(ApplePurchaseConfirmationService.class);

    private final AppleJwsVerifier jwsVerifier;
    private final PurchaseEventRecorder purchaseEventRecorder;
    private final UserSubscriptionRepository subscriptionRepository;
    private final EntitlementService entitlementService;
    private final String expectedBundleId;
    private final String expectedProductId;

    public ApplePurchaseConfirmationService(
            AppleJwsVerifier jwsVerifier,
            PurchaseEventRecorder purchaseEventRecorder,
            UserSubscriptionRepository subscriptionRepository,
            EntitlementService entitlementService,
            @Value("${app.subscription.apple.bundle-id}") String expectedBundleId,
            @Value("${app.subscription.apple.product-id}") String expectedProductId
    ) {
        this.jwsVerifier = jwsVerifier;
        this.purchaseEventRecorder = purchaseEventRecorder;
        this.subscriptionRepository = subscriptionRepository;
        this.entitlementService = entitlementService;
        this.expectedBundleId = expectedBundleId;
        this.expectedProductId = expectedProductId;
    }

    @Transactional
    public ApplePurchaseConfirmationResponse confirm(UUID userId, ApplePurchaseConfirmationRequest request) {
        JsonNode transaction;
        try {
            transaction = jwsVerifier.verifyAndDecode(request.signedTransactionInfo());
        } catch (AppleJwsVerificationException error) {
            log.warn("Rejected purchase confirmation for user {}: {}", userId, error.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to verify this purchase");
        }

        String originalTransactionId = transaction.path("originalTransactionId").asText(null);
        String transactionId = transaction.path("transactionId").asText(null);
        String productId = transaction.path("productId").asText(null);
        if (originalTransactionId == null || transactionId == null || productId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Purchase transaction is missing required fields");
        }

        // A validly Apple-signed transaction for a DIFFERENT app would otherwise pass JWS
        // verification just as well as one of ours — bundleId is what ties a transaction to
        // this specific app (must match mobile/app.json's ios.bundleIdentifier).
        String bundleId = transaction.path("bundleId").asText(null);
        if (!expectedBundleId.equals(bundleId)) {
            log.warn("Rejected purchase confirmation for user {}: bundleId {} does not match expected {}",
                    userId, bundleId, expectedBundleId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to verify this purchase");
        }

        // A validly Apple-signed transaction for a DIFFERENT product under this same app/bundle
        // would otherwise pass every check above just as well as a real PATH Plus purchase —
        // this is what actually ties the transaction to the PATH Plus subscription specifically,
        // never granting entitlement for an unrelated product id.
        if (!expectedProductId.equals(productId)) {
            log.warn("Rejected purchase confirmation for user {}: productId {} does not match expected {}",
                    userId, productId, expectedProductId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to verify this purchase");
        }

        UUID appAccountUserId = parseUserId(transaction.path("appAccountToken").asText(null));
        if (appAccountUserId == null || !appAccountUserId.equals(userId)) {
            // Covers both "appAccountToken was never set" (a client bug, or a sandbox
            // transaction from before this was wired up) and "set to a different user" —
            // either way, this transaction cannot be attributed to the calling account.
            log.warn("Purchase confirmation appAccountToken mismatch for user {} on transaction {}",
                    userId, originalTransactionId);
            return ApplePurchaseConfirmationResponse.ownershipConflict(
                    "This purchase is not associated with your account. Please contact support.");
        }

        SubscriptionEnvironment environment = "Production".equalsIgnoreCase(transaction.path("environment").asText(""))
                ? SubscriptionEnvironment.PRODUCTION
                : SubscriptionEnvironment.SANDBOX;
        OffsetDateTime expiresAt = epochMillisToOffsetDateTime(transaction.path("expiresDate").asLong(0));
        boolean autoRenewStatus = true; // StoreKit 2's JWSTransaction itself carries no renewal-status field (see signedRenewalInfo on the webhook path) — a client-confirmed purchase is, by definition, an active one just completed.

        // Idempotency: a client that retries this call (e.g. after a dropped response) for the
        // exact same transaction must never be treated as a second, independent purchase.
        boolean isNewConfirmation = purchaseEventRecorder.recordIfNew(
                SubscriptionPlatform.APPLE_APP_STORE,
                "CLIENT_PURCHASE_CONFIRMATION",
                "client-confirm:" + transactionId,
                transaction.toString(),
                null,
                PurchaseEventOutcome.PROCESSED);

        Optional<UserSubscription> existing = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId);

        if (existing.isPresent() && !existing.get().getUserId().equals(userId)) {
            // Someone else's account already owns this originalTransactionId (e.g. the same
            // Apple ID purchased under two different PATH accounts). Never reassign silently.
            log.warn("Purchase confirmation ownership conflict: transaction {} already belongs to a different user",
                    originalTransactionId);
            return ApplePurchaseConfirmationResponse.ownershipConflict(
                    "This purchase is already associated with a different account. Please contact support.");
        }

        if (existing.isPresent() && existing.get().getStatus() == SubscriptionStatus.REVOKED) {
            // A client replaying its own (now-revoked, e.g. refunded/charged-back) transaction
            // JWS must never resurrect it — only an admin/webhook-driven path may change a
            // REVOKED subscription's status. Return the current (still-revoked) entitlement
            // untouched rather than silently restoring access.
            log.warn("Ignoring purchase confirmation replay for revoked transaction {}", originalTransactionId);
            return ApplePurchaseConfirmationResponse.entitled(entitlementService.resolveEntitlement(userId));
        }

        if (!isNewConfirmation && existing.isPresent()) {
            // Redelivery of a confirmation we've already applied — return the current
            // entitlement without re-deriving anything from this (possibly stale, if a
            // webhook already advanced the subscription further) payload.
            return ApplePurchaseConfirmationResponse.entitled(entitlementService.resolveEntitlement(userId));
        }

        UserSubscription subscription = existing.orElseGet(() -> new UserSubscription(
                userId,
                SubscriptionPlatform.APPLE_APP_STORE,
                productId,
                originalTransactionId,
                SubscriptionStatus.ACTIVE,
                environment,
                OffsetDateTime.now(ZoneOffset.UTC),
                expiresAt,
                autoRenewStatus));
        subscription.renew(OffsetDateTime.now(ZoneOffset.UTC), expiresAt, autoRenewStatus);
        subscriptionRepository.saveAndFlush(subscription);

        return ApplePurchaseConfirmationResponse.entitled(entitlementService.resolveEntitlement(userId));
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
