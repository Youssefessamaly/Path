package com.internplatform.admin.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Append-only record of a sensitive administrative action. Never updated or deleted after
 * creation — see AdminAuditLogRepository, which deliberately exposes no update/delete methods
 * beyond what JpaRepository provides for test cleanup. Written exclusively through
 * AdminAuditLogger, which is the single place responsible for keeping metadataJson free of
 * passwords, tokens, storage credentials, or full CV/body text.
 */
@Entity
@Table(name = "admin_audit_log")
public class AdminAuditLog {

    @Id
    private UUID id;

    @Column(name = "admin_user_id", nullable = false)
    private UUID adminUserId;

    @Column(name = "action", nullable = false, length = 100)
    private String action;

    @Column(name = "target_type", length = 50)
    private String targetType;

    @Column(name = "target_id")
    private UUID targetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 20)
    private AdminAuditOutcome outcome;

    @Column(name = "metadata_json", length = 2000)
    private String metadataJson;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected AdminAuditLog() {
    }

    public AdminAuditLog(
            UUID adminUserId,
            String action,
            String targetType,
            UUID targetId,
            AdminAuditOutcome outcome,
            String metadataJson
    ) {
        this.adminUserId = adminUserId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.outcome = outcome;
        this.metadataJson = metadataJson;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public UUID getAdminUserId() {
        return adminUserId;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public AdminAuditOutcome getOutcome() {
        return outcome;
    }

    public String getMetadataJson() {
        return metadataJson;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
