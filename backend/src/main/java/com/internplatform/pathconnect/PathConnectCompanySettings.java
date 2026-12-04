package com.internplatform.pathconnect;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** A missing row for a company means "never configured" — see
 *  CompanyPathConnectSettingsService, which treats that the same as disabled/default-capacity
 *  rather than creating a row on every read. */
@Entity
@Table(name = "path_connect_company_settings")
public class PathConnectCompanySettings {

    @Id
    private UUID id;

    @Column(name = "company_profile_id", nullable = false)
    private UUID companyProfileId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "monthly_request_capacity", nullable = false)
    private int monthlyRequestCapacity;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PathConnectCompanySettings() {
    }

    public PathConnectCompanySettings(UUID companyProfileId, boolean enabled, int monthlyRequestCapacity) {
        this.companyProfileId = companyProfileId;
        this.enabled = enabled;
        this.monthlyRequestCapacity = monthlyRequestCapacity;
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

    public void update(boolean enabled, int monthlyRequestCapacity) {
        this.enabled = enabled;
        this.monthlyRequestCapacity = monthlyRequestCapacity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyProfileId() {
        return companyProfileId;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getMonthlyRequestCapacity() {
        return monthlyRequestCapacity;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
