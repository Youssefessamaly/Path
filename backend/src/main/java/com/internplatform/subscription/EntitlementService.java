package com.internplatform.subscription;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * The single checkpoint every PATH Plus feature calls before doing anything — same role for
 * subscriptions that CompanyAccessResolver plays for company access. A user can accumulate more
 * than one UserSubscription row over its lifetime (e.g. a sandbox grant, then later a real store
 * purchase); this class decides which row currently speaks for the user's access, the entity
 * itself only models one row's own lifecycle.
 */
@Component
public class EntitlementService {

    private final UserSubscriptionRepository subscriptionRepository;

    public EntitlementService(UserSubscriptionRepository subscriptionRepository) {
        this.subscriptionRepository = subscriptionRepository;
    }

    @Transactional(readOnly = true)
    public boolean isPlusActive(UUID userId) {
        return resolveEntitlement(userId).active();
    }

    /** Throws 402 Payment Required — deliberately distinct from 403 Forbidden so mobile/web
     *  clients can tell "you're allowed here but need to subscribe" apart from "you're not
     *  allowed here at all" without a custom error code. */
    @Transactional(readOnly = true)
    public void requireActive(UUID userId) {
        if (!isPlusActive(userId)) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "PATH Plus subscription required");
        }
    }

    @Transactional(readOnly = true)
    public EntitlementContext resolveEntitlement(UUID userId) {
        List<UserSubscription> subscriptions = subscriptionRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        if (subscriptions.isEmpty()) {
            return EntitlementContext.none();
        }

        return subscriptions.stream()
                .filter(subscription -> subscription.getStatus() == SubscriptionStatus.ACTIVE
                        || subscription.getStatus() == SubscriptionStatus.GRACE)
                .findFirst()
                .map(EntitlementContext::fromSubscription)
                // No currently-active row: report the most recently created row's terminal
                // status (EXPIRED/REVOKED) rather than silently claiming "never subscribed".
                .orElseGet(() -> EntitlementContext.fromSubscription(subscriptions.get(0)));
    }
}
