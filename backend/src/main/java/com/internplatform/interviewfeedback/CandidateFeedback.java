package com.internplatform.interviewfeedback;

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
 * Candidate-facing content — the only interview-feedback data an intern ever sees, and only
 * once status is PUBLISHED. See InterviewAssessment for why this is a deliberately separate
 * entity from internal notes.
 *
 * editBeforePublish() is for DRAFT/PENDING_APPROVAL/APPROVED (an edit always drops back to
 * DRAFT, since it invalidates whatever approval existed). editAfterPublish() is the different
 * path for an already-PUBLISHED row — see CandidateFeedbackService, which snapshots the
 * pre-edit content into a CandidateFeedbackRevision (V44) before calling it; this entity
 * itself has no revision-awareness, by design.
 */
@Entity
@Table(name = "interview_feedback_candidate_feedback")
public class CandidateFeedback {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FeedbackStatus status = FeedbackStatus.DRAFT;

    @Column(name = "strengths", length = 2000)
    private String strengths;

    @Column(name = "growth_areas", length = 2000)
    private String growthAreas;

    @Column(name = "summary", length = 2000)
    private String summary;

    @Column(name = "approved_by_user_id")
    private UUID approvedByUserId;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected CandidateFeedback() {
    }

    public CandidateFeedback(UUID sessionId) {
        this.sessionId = sessionId;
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

    public void editBeforePublish(String strengths, String growthAreas, String summary) {
        this.strengths = strengths;
        this.growthAreas = growthAreas;
        this.summary = summary;
        this.status = FeedbackStatus.DRAFT;
        this.approvedByUserId = null;
        this.approvedAt = null;
    }

    public void editAfterPublish(String strengths, String growthAreas, String summary) {
        this.strengths = strengths;
        this.growthAreas = growthAreas;
        this.summary = summary;
        // status, approvedBy/At and publishedAt are deliberately left untouched — the content
        // changed, nothing about the publish/approval history did.
    }

    public void submitForApproval() {
        this.status = FeedbackStatus.PENDING_APPROVAL;
    }

    public void approve(UUID approvedByUserId, OffsetDateTime approvedAt) {
        this.status = FeedbackStatus.APPROVED;
        this.approvedByUserId = approvedByUserId;
        this.approvedAt = approvedAt;
    }

    public void publish(OffsetDateTime publishedAt) {
        this.status = FeedbackStatus.PUBLISHED;
        this.publishedAt = publishedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public FeedbackStatus getStatus() {
        return status;
    }

    public String getStrengths() {
        return strengths;
    }

    public String getGrowthAreas() {
        return growthAreas;
    }

    public String getSummary() {
        return summary;
    }

    public UUID getApprovedByUserId() {
        return approvedByUserId;
    }

    public OffsetDateTime getApprovedAt() {
        return approvedAt;
    }

    public OffsetDateTime getPublishedAt() {
        return publishedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
