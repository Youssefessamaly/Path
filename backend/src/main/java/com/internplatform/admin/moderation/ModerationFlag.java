package com.internplatform.admin.moderation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * An admin-raised moderation flag on a user, company, or internship — not a representation of
 * an end-user "report" (PATH has no such feature in the mobile app or company-web today; see
 * AdminModerationService's class comment). OPEN -> RESOLVED is the only transition; there is no
 * reopen, matching this increment's minimal scope.
 */
@Entity
@Table(name = "admin_moderation_flags")
public class ModerationFlag {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 50)
    private ModerationTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "raised_by_admin_id", nullable = false)
    private UUID raisedByAdminId;

    @Column(name = "note", nullable = false, length = 2000)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ModerationFlagStatus status = ModerationFlagStatus.OPEN;

    @Column(name = "resolved_by_admin_id")
    private UUID resolvedByAdminId;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolution_note", length = 2000)
    private String resolutionNote;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected ModerationFlag() {
    }

    public ModerationFlag(ModerationTargetType targetType, UUID targetId, UUID raisedByAdminId, String note) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.raisedByAdminId = raisedByAdminId;
        this.note = note;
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

    public void resolve(UUID resolvedByAdminId, String resolutionNote, OffsetDateTime resolvedAt) {
        this.status = ModerationFlagStatus.RESOLVED;
        this.resolvedByAdminId = resolvedByAdminId;
        this.resolutionNote = resolutionNote;
        this.resolvedAt = resolvedAt;
    }

    public UUID getId() {
        return id;
    }

    public ModerationTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public UUID getRaisedByAdminId() {
        return raisedByAdminId;
    }

    public String getNote() {
        return note;
    }

    public ModerationFlagStatus getStatus() {
        return status;
    }

    public UUID getResolvedByAdminId() {
        return resolvedByAdminId;
    }

    public OffsetDateTime getResolvedAt() {
        return resolvedAt;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
