package com.internplatform.pathconnect;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** One row per (student, calendar month). Only ever mutated through
 *  PathConnectQuotaService, which holds a pessimistic lock on this exact row for the
 *  increment-if-under-limit check — see that class for why. */
@Entity
@Table(name = "path_connect_request_quota")
public class PathConnectRequestQuota {

    @Id
    private UUID id;

    @Column(name = "intern_user_id", nullable = false)
    private UUID internUserId;

    @Column(name = "period_month", nullable = false, length = 7)
    private String periodMonth;

    @Column(name = "request_count", nullable = false)
    private int requestCount;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PathConnectRequestQuota() {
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

    public void increment() {
        this.requestCount++;
    }

    public UUID getInternUserId() {
        return internUserId;
    }

    public String getPeriodMonth() {
        return periodMonth;
    }

    public int getRequestCount() {
        return requestCount;
    }

    public long getVersion() {
        return version;
    }
}
