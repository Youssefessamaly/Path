package com.internplatform.subscription;

import com.internplatform.subscription.apple.ApplePurchaseConfirmationRequest;
import com.internplatform.subscription.apple.ApplePurchaseConfirmationResponse;
import com.internplatform.subscription.apple.ApplePurchaseConfirmationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Access enforced entirely by SecurityConfig's existing /api/v1/intern/** matcher — same
 *  convention as every other intern-facing controller. */
@RestController
@RequestMapping("/api/v1/intern/subscriptions")
public class InternSubscriptionController {

    private final EntitlementService entitlementService;
    private final SubscriptionSyncService syncService;
    private final ApplePurchaseConfirmationService applePurchaseConfirmationService;

    public InternSubscriptionController(
            EntitlementService entitlementService,
            SubscriptionSyncService syncService,
            ApplePurchaseConfirmationService applePurchaseConfirmationService
    ) {
        this.entitlementService = entitlementService;
        this.syncService = syncService;
        this.applePurchaseConfirmationService = applePurchaseConfirmationService;
    }

    @GetMapping("/status")
    public EntitlementContext status(@AuthenticationPrincipal Jwt jwt) {
        return entitlementService.resolveEntitlement(currentUserId(jwt));
    }

    @PostMapping("/sync")
    public EntitlementContext sync(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SubscriptionSyncRequest request) {
        return syncService.sync(currentUserId(jwt), request.originalTransactionId());
    }

    /** Called by the mobile client immediately after expo-iap resolves a purchase/restore —
     *  see ApplePurchaseConfirmationService for the verification + attribution rules. This is
     *  the fast path; AppleNotificationProcessor independently applies the same transaction
     *  whenever Apple's own webhook arrives, so a confirmation never depends on the client
     *  calling this at all. */
    @PostMapping("/confirm-purchase")
    public ApplePurchaseConfirmationResponse confirmPurchase(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ApplePurchaseConfirmationRequest request
    ) {
        return applePurchaseConfirmationService.confirm(currentUserId(jwt), request);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
