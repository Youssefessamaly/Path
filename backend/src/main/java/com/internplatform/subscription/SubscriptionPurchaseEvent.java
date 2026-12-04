package com.internplatform.subscription;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Read-only from the application's point of view: rows are only ever created by
 * PurchaseEventRecorder's native INSERT ... ON CONFLICT (provider_event_id) DO NOTHING, never
 * through repository.save(). That native insert is what makes duplicate webhook delivery safe
 * under concurrency — a plain JPA save-then-catch-DataIntegrityViolationException would risk
 * marking the caller's transaction rollback-only on the very collision it's meant to tolerate.
 */
@Entity
@Table(name = "subscription_purchase_events")
public class SubscriptionPurchaseEvent {

    @Id
    private UUID id;

    @Column(name = "subscription_id")
    private UUID subscriptionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 20)
    private SubscriptionPlatform platform;

    @Column(name = "notification_type", nullable = false, length = 100)
    private String notificationType;

    @Column(name = "provider_event_id", nullable = false, length = 300)
    private String providerEventId;

    @Column(name = "raw_payload_json", length = 8000)
    private String rawPayloadJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 20)
    private PurchaseEventOutcome outcome;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected SubscriptionPurchaseEvent() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getSubscriptionId() {
        return subscriptionId;
    }

    public SubscriptionPlatform getPlatform() {
        return platform;
    }

    public String getNotificationType() {
        return notificationType;
    }

    public String getProviderEventId() {
        return providerEventId;
    }

    public String getRawPayloadJson() {
        return rawPayloadJson;
    }

    public PurchaseEventOutcome getOutcome() {
        return outcome;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
