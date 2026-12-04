package com.internplatform.subscription;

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

    public InternSubscriptionController(EntitlementService entitlementService, SubscriptionSyncService syncService) {
        this.entitlementService = entitlementService;
        this.syncService = syncService;
    }

    @GetMapping("/status")
    public EntitlementContext status(@AuthenticationPrincipal Jwt jwt) {
        return entitlementService.resolveEntitlement(currentUserId(jwt));
    }

    @PostMapping("/sync")
    public EntitlementContext sync(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SubscriptionSyncRequest request) {
        return syncService.sync(currentUserId(jwt), request.originalTransactionId());
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
