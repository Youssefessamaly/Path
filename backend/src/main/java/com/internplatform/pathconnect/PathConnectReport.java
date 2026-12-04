package com.internplatform.pathconnect;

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

/** A real end-user report — see this migration's own comment for why it is deliberately not
 *  forced through admin_moderation_flags. OPEN -> REVIEWED/DISMISSED is the only transition;
 *  there is no reopen, matching admin_moderation_flags' own minimal-scope precedent. */
@Entity
@Table(name = "path_connect_reports")
public class PathConnectReport {

    @Id
    private UUID id;

    @Column(name = "reporter_user_id", nullable = false)
    private UUID reporterUserId;

    @Column(name = "reported_representative_id", nullable = false)
    private UUID reportedRepresentativeId;

    @Column(name = "request_id")
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 30)
    private ReportReason reason;

    @Column(name = "details", length = 1000)
    private String details;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReportStatus status = ReportStatus.OPEN;

    @Column(name = "reviewed_by_admin_id")
    private UUID reviewedByAdminId;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "resolution_note", length = 2000)
    private String resolutionNote;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected PathConnectReport() {
    }

    public PathConnectReport(UUID reporterUserId, UUID reportedRepresentativeId, UUID requestId,
                              ReportReason reason, String details) {
        this.reporterUserId = reporterUserId;
        this.reportedRepresentativeId = reportedRepresentativeId;
        this.requestId = requestId;
        this.reason = reason;
        this.details = details;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void review(UUID reviewedByAdminId, ReportStatus status, String resolutionNote, OffsetDateTime reviewedAt) {
        this.status = status;
        this.reviewedByAdminId = reviewedByAdminId;
        this.resolutionNote = resolutionNote;
        this.reviewedAt = reviewedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getReporterUserId() {
        return reporterUserId;
    }

    public UUID getReportedRepresentativeId() {
        return reportedRepresentativeId;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public ReportReason getReason() {
        return reason;
    }

    public String getDetails() {
        return details;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public UUID getReviewedByAdminId() {
        return reviewedByAdminId;
    }

    public OffsetDateTime getReviewedAt() {
        return reviewedAt;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
