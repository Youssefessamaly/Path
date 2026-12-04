package com.internplatform.subscription;

import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class EntitlementServiceTest {

    @Autowired
    private EntitlementService entitlementService;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User createUser() {
        return userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), Role.INTERN));
    }

    private UserSubscription createSubscription(UUID userId, SubscriptionStatus status, String originalTransactionId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UserSubscription subscription = new UserSubscription(
                userId,
                SubscriptionPlatform.APPLE_APP_STORE,
                "com.path.plus.monthly",
                originalTransactionId,
                status,
                SubscriptionEnvironment.SANDBOX,
                now.minusDays(1),
                now.plusDays(29),
                true
        );
        return subscriptionRepository.saveAndFlush(subscription);
    }

    @Test
    void userWithNoSubscriptionIsNotPlusActive() {
        User user = createUser();

        assertThat(entitlementService.isPlusActive(user.getId())).isFalse();

        EntitlementContext context = entitlementService.resolveEntitlement(user.getId());
        assertThat(context.active()).isFalse();
        assertThat(context.status()).isNull();
    }

    @Test
    void activeSubscriptionGrantsAccess() {
        User user = createUser();
        createSubscription(user.getId(), SubscriptionStatus.ACTIVE, "txn-" + UUID.randomUUID());

        assertThat(entitlementService.isPlusActive(user.getId())).isTrue();
        entitlementService.requireActive(user.getId());
    }

    @Test
    void gracePeriodSubscriptionStillGrantsAccess() {
        User user = createUser();
        createSubscription(user.getId(), SubscriptionStatus.GRACE, "txn-" + UUID.randomUUID());

        assertThat(entitlementService.isPlusActive(user.getId())).isTrue();
    }

    @Test
    void expiredSubscriptionDeniesAccessButReportsItsOwnTerminalStatus() {
        User user = createUser();
        createSubscription(user.getId(), SubscriptionStatus.EXPIRED, "txn-" + UUID.randomUUID());

        assertThat(entitlementService.isPlusActive(user.getId())).isFalse();
        assertThat(entitlementService.resolveEntitlement(user.getId()).status())
                .isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    void revokedSubscriptionDeniesAccess() {
        User user = createUser();
        createSubscription(user.getId(), SubscriptionStatus.REVOKED, "txn-" + UUID.randomUUID());

        assertThat(entitlementService.isPlusActive(user.getId())).isFalse();
    }

    @Test
    void requireActiveThrows402WhenNotSubscribed() {
        User user = createUser();

        assertThatThrownBy(() -> entitlementService.requireActive(user.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.PAYMENT_REQUIRED));
    }

    @Test
    void mostRecentlyCreatedActiveRowWinsOverAnOlderExpiredRow() {
        User user = createUser();
        createSubscription(user.getId(), SubscriptionStatus.EXPIRED, "txn-old-" + UUID.randomUUID());
        createSubscription(user.getId(), SubscriptionStatus.ACTIVE, "txn-new-" + UUID.randomUUID());

        EntitlementContext context = entitlementService.resolveEntitlement(user.getId());
        assertThat(context.active()).isTrue();
        assertThat(context.status()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void duplicatePlatformTransactionIsRejectedByTheDatabase() {
        User user = createUser();
        String sharedTransactionId = "txn-" + UUID.randomUUID();
        createSubscription(user.getId(), SubscriptionStatus.ACTIVE, sharedTransactionId);

        assertThatThrownBy(() -> createSubscription(user.getId(), SubscriptionStatus.ACTIVE, sharedTransactionId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
