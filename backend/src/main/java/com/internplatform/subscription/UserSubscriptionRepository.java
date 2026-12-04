package com.internplatform.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, UUID> {

    List<UserSubscription> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<UserSubscription> findByPlatformAndOriginalTransactionId(
            SubscriptionPlatform platform, String originalTransactionId);

    Optional<UserSubscription> findByUserIdAndPlatform(UUID userId, SubscriptionPlatform platform);
}
