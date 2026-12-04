package com.internplatform.pathconnect;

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

/** userId is unique at the database level — one user represents at most one company at a
 *  time. A REVOKED or DECLINED row can be re-invited (see RepresentativeInviteService), which
 *  reuses this same row rather than creating a second one for the same user. */
@Entity
@Table(name = "path_connect_representatives")
public class PathConnectRepresentative {

    @Id
    private UUID id;

    @Column(name = "company_profile_id", nullable = false)
    private UUID companyProfileId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "invited_by_user_id", nullable = false)
    private UUID invitedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RepresentativeStatus status;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Column(name = "title", length = 150)
    private String title;

    @Column(name = "bio", length = 1000)
    private String bio;

    @Column(name = "accepted_at")
    private OffsetDateTime acceptedAt;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PathConnectRepresentative() {
    }

    public PathConnectRepresentative(
            UUID companyProfileId, UUID userId, UUID invitedByUserId,
            String displayName, String title, String bio
    ) {
        this.companyProfileId = companyProfileId;
        this.userId = userId;
        this.invitedByUserId = invitedByUserId;
        this.displayName = displayName;
        this.title = title;
        this.bio = bio;
        this.status = RepresentativeStatus.INVITED;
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

    /** Re-invites this exact row (only valid from DECLINED/REVOKED) rather than requiring a
     *  fresh row — userId is unique, so a second invite for the same person must reuse this
     *  one. */
    public void reinvite(UUID invitedByUserId, String displayName, String title, String bio) {
        this.status = RepresentativeStatus.INVITED;
        this.invitedByUserId = invitedByUserId;
        this.displayName = displayName;
        this.title = title;
        this.bio = bio;
        this.acceptedAt = null;
        this.revokedAt = null;
    }

    public void accept(OffsetDateTime acceptedAt) {
        this.status = RepresentativeStatus.ACTIVE;
        this.acceptedAt = acceptedAt;
    }

    public void decline() {
        this.status = RepresentativeStatus.DECLINED;
    }

    public void revoke(OffsetDateTime revokedAt) {
        this.status = RepresentativeStatus.REVOKED;
        this.revokedAt = revokedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyProfileId() {
        return companyProfileId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getInvitedByUserId() {
        return invitedByUserId;
    }

    public RepresentativeStatus getStatus() {
        return status;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getTitle() {
        return title;
    }

    public String getBio() {
        return bio;
    }

    public OffsetDateTime getAcceptedAt() {
        return acceptedAt;
    }

    public OffsetDateTime getRevokedAt() {
        return revokedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
