package com.internplatform.subscription;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * One purchase lineage's entitlement record. A user may accumulate more than one row over time
 * (e.g. a sandbox grant followed later by a real store purchase) — EntitlementService.
 * resolveEntitlement is what decides which row currently grants access, this entity only models
 * a single subscription's own lifecycle.
 *
 * status is written exclusively by webhook/sync processing (see
 * com.internplatform.subscription.apple/google and SandboxSubscriptionGrantController) and is
 * never derived from currentPeriodEnd/gracePeriodEnd at read time, so a delayed renewal webhook
 * cannot cause access to flap within a single request.
 */
@Entity
@Table(name = "user_subscriptions")
public class UserSubscription {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 20)
    private SubscriptionPlatform platform;

    @Column(name = "product_id", nullable = false, length = 100)
    private String productId;

    @Column(name = "original_transaction_id", length = 200)
    private String originalTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SubscriptionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 20)
    private SubscriptionEnvironment environment;

    @Column(name = "current_period_start", nullable = false)
    private OffsetDateTime currentPeriodStart;

    @Column(name = "current_period_end", nullable = false)
    private OffsetDateTime currentPeriodEnd;

    @Column(name = "grace_period_end")
    private OffsetDateTime gracePeriodEnd;

    @Column(name = "auto_renew_status", nullable = false)
    private boolean autoRenewStatus;

    @Column(name = "revoked_reason", length = 500)
    private String revokedReason;

    @Column(name = "granted_by_admin_id")
    private UUID grantedByAdminId;

    @Column(name = "grant_note", length = 500)
    private String grantNote;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected UserSubscription() {
    }

    public UserSubscription(
            UUID userId,
            SubscriptionPlatform platform,
            String productId,
            String originalTransactionId,
            SubscriptionStatus status,
            SubscriptionEnvironment environment,
            OffsetDateTime currentPeriodStart,
            OffsetDateTime currentPeriodEnd,
            boolean autoRenewStatus
    ) {
        this.userId = userId;
        this.platform = platform;
        this.productId = productId;
        this.originalTransactionId = originalTransactionId;
        this.status = status;
        this.environment = environment;
        this.currentPeriodStart = currentPeriodStart;
        this.currentPeriodEnd = currentPeriodEnd;
        this.autoRenewStatus = autoRenewStatus;
    }

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void renew(OffsetDateTime periodStart, OffsetDateTime periodEnd, boolean autoRenewStatus) {
        this.status = SubscriptionStatus.ACTIVE;
        this.currentPeriodStart = periodStart;
        this.currentPeriodEnd = periodEnd;
        this.gracePeriodEnd = null;
        this.autoRenewStatus = autoRenewStatus;
    }

    public void enterGracePeriod(OffsetDateTime gracePeriodEnd) {
        this.status = SubscriptionStatus.GRACE;
        this.gracePeriodEnd = gracePeriodEnd;
    }

    public void expire() {
        this.status = SubscriptionStatus.EXPIRED;
    }

    public void revoke(String reason) {
        this.status = SubscriptionStatus.REVOKED;
        this.revokedReason = reason;
    }

    public void grantManually(UUID adminId, String note, OffsetDateTime periodEnd) {
        this.status = SubscriptionStatus.ACTIVE;
        this.grantedByAdminId = adminId;
        this.grantNote = note;
        this.currentPeriodEnd = periodEnd;
        this.autoRenewStatus = false;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public SubscriptionPlatform getPlatform() {
        return platform;
    }

    public String getProductId() {
        return productId;
    }

    public String getOriginalTransactionId() {
        return originalTransactionId;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public SubscriptionEnvironment getEnvironment() {
        return environment;
    }

    public OffsetDateTime getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    public OffsetDateTime getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    public OffsetDateTime getGracePeriodEnd() {
        return gracePeriodEnd;
    }

    public boolean isAutoRenewStatus() {
        return autoRenewStatus;
    }

    public String getRevokedReason() {
        return revokedReason;
    }

    public UUID getGrantedByAdminId() {
        return grantedByAdminId;
    }

    public String getGrantNote() {
        return grantNote;
    }

    public long getVersion() {
        return version;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
