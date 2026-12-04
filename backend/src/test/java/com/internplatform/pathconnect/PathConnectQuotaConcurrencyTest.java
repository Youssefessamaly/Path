package com.internplatform.pathconnect;

import com.internplatform.ats.access.AtsMemberRole;
import com.internplatform.ats.access.CompanyMember;
import com.internplatform.ats.access.CompanyMemberRepository;
import com.internplatform.ats.access.MemberStatus;
import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.subscription.SubscriptionTestFixtures;
import com.internplatform.subscription.UserSubscriptionRepository;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves the student-monthly-quota check is safe under REAL concurrency, not just correct in
 *  a single thread — same TestTransaction-forced-commit technique as
 *  AtsApplicationIntakeServiceTest's equivalent test, since the worker threads below have no
 *  ambient transaction of their own and can only see committed fixture data. */
@SpringBootTest
@Transactional
class PathConnectQuotaConcurrencyTest {

    @Autowired
    private PathConnectRequestService requestService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CompanyProfileRepository companyProfileRepository;

    @Autowired
    private CompanyMemberRepository companyMemberRepository;

    @Autowired
    private PathConnectCompanySettingsRepository settingsRepository;

    @Autowired
    private PathConnectRepresentativeRepository representativeRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    @Test
    void onlyExactlyTheQuotaLimitSucceedsUnderConcurrentRequests() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = new CompanyProfile(owner.getId());
        profile.setCompanyName("Pathora Technologies");
        profile.setIndustry("Software");
        profile.setCompanySize("11-50");
        profile.setLocation("Cairo, Egypt");
        profile.setDescription("We build tools that connect interns with great companies.");
        profile.setContactName("Sara Ahmed");
        profile.setContactPhone("+201012345678");
        profile.markOnboardingCompleted(OffsetDateTime.now(ZoneOffset.UTC));
        profile.recordApprovalDecision(ApprovalStatus.APPROVED, OffsetDateTime.now(ZoneOffset.UTC));
        companyProfileRepository.saveAndFlush(profile);

        settingsRepository.saveAndFlush(new PathConnectCompanySettings(profile.getId(), true, 50));

        User repUser = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative representative = new PathConnectRepresentative(
                profile.getId(), repUser.getId(), owner.getId(), "Sara the Recruiter", "Talent Lead", "Happy to help.");
        representative.accept(OffsetDateTime.now(ZoneOffset.UTC));
        representativeRepository.saveAndFlush(representative);

        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        // Worker threads below have no ambient transaction of their own, so the fixture data
        // above must actually be committed for them to see it.
        TestTransaction.flagForCommit();
        TestTransaction.end();

        int threadCount = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger quotaExceededCount = new AtomicInteger();

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    readyLatch.countDown();
                    try {
                        startLatch.await();
                        requestService.create(intern.getId(),
                                new CreateConnectRequestRequest(representative.getId(), "Hi there!"));
                        successCount.incrementAndGet();
                    } catch (ResponseStatusException error) {
                        quotaExceededCount.incrementAndGet();
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }

            readyLatch.await(5, TimeUnit.SECONDS);
            startLatch.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }

        assertThat(successCount.get()).isEqualTo(2);
        assertThat(quotaExceededCount.get()).isEqualTo(threadCount - 2);

        TestTransaction.start();
        // repUser first: deleting it cascades away the path_connect_representatives row (its
        // user_id FK is ON DELETE CASCADE), which is what currently references owner via
        // invited_by_user_id (ON DELETE RESTRICT) — deleting owner before that row is gone
        // would violate that restriction.
        userRepository.deleteById(repUser.getId());
        userRepository.deleteById(owner.getId());
        userRepository.deleteById(intern.getId());
        TestTransaction.flagForCommit();
        TestTransaction.end();
    }
}
