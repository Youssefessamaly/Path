package com.internplatform.subscription;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class PurchaseEventRecorderTest {

    @Autowired
    private PurchaseEventRecorder recorder;

    @Autowired
    private SubscriptionPurchaseEventRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void firstDeliveryOfAnEventIsRecordedAsNew() {
        String providerEventId = "apple-" + UUID.randomUUID();

        boolean isNew = recorder.recordIfNew(
                SubscriptionPlatform.APPLE_APP_STORE, "SUBSCRIBED", providerEventId, "{}", null,
                PurchaseEventOutcome.PROCESSED);

        assertThat(isNew).isTrue();
        assertThat(repository.findByProviderEventId(providerEventId)).isPresent();
    }

    @Test
    void redeliveredEventIsIgnoredAsADuplicate() {
        String providerEventId = "apple-" + UUID.randomUUID();

        boolean firstAttempt = recorder.recordIfNew(
                SubscriptionPlatform.APPLE_APP_STORE, "SUBSCRIBED", providerEventId, "{}", null,
                PurchaseEventOutcome.PROCESSED);
        boolean secondAttempt = recorder.recordIfNew(
                SubscriptionPlatform.APPLE_APP_STORE, "SUBSCRIBED", providerEventId, "{}", null,
                PurchaseEventOutcome.PROCESSED);

        assertThat(firstAttempt).isTrue();
        assertThat(secondAttempt).isFalse();
        assertThat(repository.count()).isEqualTo(1);
    }

    /** Exercises real concurrency against the database, same pattern as
     *  AtsApplicationIntakeServiceTest's concurrency test: N threads race to record the exact
     *  same provider_event_id, and the unique index must let exactly one of them win. Each
     *  worker thread's insert commits on its own connection (recordIfNew's @Transactional has
     *  no ambient transaction to join on those threads), so unlike every other test here this
     *  one explicitly deletes what it created in a REQUIRES_NEW transaction rather than relying
     *  on this test method's own rollback. */
    @Test
    void concurrentDeliveryOfTheSameEventIsRecordedExactlyOnce() throws InterruptedException {
        String providerEventId = "apple-concurrent-" + UUID.randomUUID();
        int threadCount = 8;

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();

        try {
            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    readyLatch.countDown();
                    try {
                        startLatch.await();
                        if (recorder.recordIfNew(SubscriptionPlatform.APPLE_APP_STORE, "SUBSCRIBED",
                                providerEventId, "{}", null, PurchaseEventOutcome.PROCESSED)) {
                            successCount.incrementAndGet();
                        }
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                });
            }

            readyLatch.await();
            startLatch.countDown();
            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(successCount.get()).isEqualTo(1);

        TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
        cleanup.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        cleanup.executeWithoutResult(status ->
                repository.findByProviderEventId(providerEventId).ifPresent(repository::delete));
    }
}
