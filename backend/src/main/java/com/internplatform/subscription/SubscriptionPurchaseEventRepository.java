package com.internplatform.subscription;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionPurchaseEventRepository extends JpaRepository<SubscriptionPurchaseEvent, UUID> {

    Optional<SubscriptionPurchaseEvent> findByProviderEventId(String providerEventId);

    /** Returns the number of rows actually inserted: 1 for a new event, 0 if provider_event_id
     *  already existed. This is the real idempotency check — see PurchaseEventRecorder. */
    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO subscription_purchase_events
                (id, subscription_id, platform, notification_type, provider_event_id, raw_payload_json, outcome, created_at)
            VALUES
                (:id, :subscriptionId, :platform, :notificationType, :providerEventId, :rawPayloadJson, :outcome, :createdAt)
            ON CONFLICT (provider_event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("subscriptionId") UUID subscriptionId,
            @Param("platform") String platform,
            @Param("notificationType") String notificationType,
            @Param("providerEventId") String providerEventId,
            @Param("rawPayloadJson") String rawPayloadJson,
            @Param("outcome") String outcome,
            @Param("createdAt") OffsetDateTime createdAt
    );
}
