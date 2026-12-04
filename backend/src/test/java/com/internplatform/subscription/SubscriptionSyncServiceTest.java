package com.internplatform.subscription;

import com.internplatform.subscription.apple.AppStoreServerApiClient;
import com.internplatform.subscription.apple.AppleTransactionStatus;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Exercises SubscriptionSyncService directly with a hand-written fake AppStoreServerApiClient
 *  — a plain Java test double is simpler here than overriding the real (Noop) Spring bean, and
 *  this is the one place that actually proves a sync CAN write state once a real client exists,
 *  which every other test in this package (running against the default Noop) cannot. */
@SpringBootTest
@Transactional
class SubscriptionSyncServiceTest {

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private EntitlementService entitlementService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User createUser() {
        return userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), Role.INTERN));
    }

    @Test
    void syncCreatesAnActiveSubscriptionWhenTheRemoteClientReportsOne() {
        User intern = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plusDays(30);

        AppStoreServerApiClient fakeClient = txnId -> Optional.of(
                new AppleTransactionStatus(txnId, true, expiresAt, true));
        SubscriptionSyncService syncService =
                new SubscriptionSyncService(fakeClient, subscriptionRepository, entitlementService);

        EntitlementContext result = syncService.sync(intern.getId(), originalTransactionId);

        assertThat(result.active()).isTrue();
        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isPresent()
                .get()
                .satisfies(subscription -> {
                    assertThat(subscription.getUserId()).isEqualTo(intern.getId());
                    assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
                });
    }

    @Test
    void syncExpiresAnExistingSubscriptionWhenTheRemoteClientReportsItIsNoLongerActive() {
        User intern = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        subscriptionRepository.saveAndFlush(new UserSubscription(
                intern.getId(), SubscriptionPlatform.APPLE_APP_STORE, "com.path.plus.monthly",
                originalTransactionId, SubscriptionStatus.ACTIVE, SubscriptionEnvironment.SANDBOX,
                now.minusDays(30), now.minusDays(1), false));

        AppStoreServerApiClient fakeClient = txnId -> Optional.of(
                new AppleTransactionStatus(txnId, false, now.minusDays(1), false));
        SubscriptionSyncService syncService =
                new SubscriptionSyncService(fakeClient, subscriptionRepository, entitlementService);

        EntitlementContext result = syncService.sync(intern.getId(), originalTransactionId);

        assertThat(result.active()).isFalse();
        assertThat(result.status()).isEqualTo(SubscriptionStatus.EXPIRED);
    }
}
