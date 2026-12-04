package com.internplatform.subscription.admin;

import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * ADMIN-only — access enforced by SecurityConfig's existing /api/v1/admin/** matcher, same
 * convention as AdminModerationController. Only exists at all when
 * app.subscription.manual-grant-enabled=true (true in application.yml for local dev, false in
 * application-prod.yml) — @ConditionalOnProperty means this bean, and therefore this endpoint,
 * does not exist in a production deployment, not merely "is rejected at runtime".
 */
@RestController
@ConditionalOnProperty(name = "app.subscription.manual-grant-enabled", havingValue = "true")
public class SandboxSubscriptionGrantController {

    private final SandboxSubscriptionGrantService grantService;

    public SandboxSubscriptionGrantController(SandboxSubscriptionGrantService grantService) {
        this.grantService = grantService;
    }

    @PostMapping("/api/v1/admin/subscriptions/manual-grant")
    public SandboxGrantResponse grant(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SandboxGrantRequest request
    ) {
        return grantService.grant(request, UUID.fromString(jwt.getSubject()));
    }
}
