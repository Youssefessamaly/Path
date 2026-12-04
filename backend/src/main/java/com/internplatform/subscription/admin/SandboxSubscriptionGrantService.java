package com.internplatform.subscription.admin;

import com.internplatform.admin.audit.AdminAuditLogger;
import com.internplatform.admin.audit.AdminAuditOutcome;
import com.internplatform.subscription.SubscriptionEnvironment;
import com.internplatform.subscription.SubscriptionPlatform;
import com.internplatform.subscription.SubscriptionStatus;
import com.internplatform.subscription.UserSubscription;
import com.internplatform.subscription.UserSubscriptionRepository;
import com.internplatform.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Grants or extends a test entitlement with no real purchase behind it — exists only so PATH
 * Plus features can be exercised end to end before App Store/Play billing is approved (see the
 * PATH Plus implementation plan, Step 5). Every grant reuses the single SANDBOX_MANUAL row per
 * user rather than accumulating one row per grant, since there is no real transaction identity
 * to distinguish separate grants by.
 */
@Service
public class SandboxSubscriptionGrantService {

    private static final int DEFAULT_DURATION_DAYS = 30;

    private final UserSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final AdminAuditLogger auditLogger;

    public SandboxSubscriptionGrantService(
            UserSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            AdminAuditLogger auditLogger
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.auditLogger = auditLogger;
    }

    @Transactional
    public SandboxGrantResponse grant(SandboxGrantRequest request, UUID actingAdminId) {
        if (!userRepository.existsById(request.userId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        int durationDays = request.durationDays() != null ? request.durationDays() : DEFAULT_DURATION_DAYS;
        OffsetDateTime periodEnd = OffsetDateTime.now(ZoneOffset.UTC).plusDays(durationDays);

        UserSubscription subscription = subscriptionRepository
                .findByUserIdAndPlatform(request.userId(), SubscriptionPlatform.SANDBOX_MANUAL)
                .orElseGet(() -> new UserSubscription(
                        request.userId(),
                        SubscriptionPlatform.SANDBOX_MANUAL,
                        request.productId(),
                        null,
                        SubscriptionStatus.ACTIVE,
                        SubscriptionEnvironment.SANDBOX,
                        OffsetDateTime.now(ZoneOffset.UTC),
                        periodEnd,
                        false
                ));

        subscription.grantManually(actingAdminId, request.note(), periodEnd);
        UserSubscription saved = subscriptionRepository.saveAndFlush(subscription);

        auditLogger.record(actingAdminId, "SUBSCRIPTION_SANDBOX_GRANT", "USER", request.userId(),
                AdminAuditOutcome.SUCCESS, Map.of("productId", request.productId(), "durationDays", durationDays));

        return new SandboxGrantResponse(saved.getId(), saved.getUserId(), saved.getStatus(), saved.getCurrentPeriodEnd());
    }
}
