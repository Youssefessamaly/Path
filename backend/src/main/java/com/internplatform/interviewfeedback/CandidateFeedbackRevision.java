package com.internplatform.interviewfeedback;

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

/** Append-only — see this migration's own comment. Written only by
 *  CandidateFeedbackService.editAfterPublish, capturing the content as it stood immediately
 *  before that edit. */
@Entity
@Table(name = "interview_feedback_revisions")
public class CandidateFeedbackRevision {

    @Id
    private UUID id;

    @Column(name = "candidate_feedback_id", nullable = false)
    private UUID candidateFeedbackId;

    @Column(name = "edited_by_user_id", nullable = false)
    private UUID editedByUserId;

    @Column(name = "previous_strengths", length = 2000)
    private String previousStrengths;

    @Column(name = "previous_growth_areas", length = 2000)
    private String previousGrowthAreas;

    @Column(name = "previous_summary", length = 2000)
    private String previousSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 20)
    private FeedbackStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    private FeedbackStatus newStatus;

    @Column(name = "edited_at", nullable = false)
    private OffsetDateTime editedAt;

    protected CandidateFeedbackRevision() {
    }

    public CandidateFeedbackRevision(
            UUID candidateFeedbackId, UUID editedByUserId, String previousStrengths,
            String previousGrowthAreas, String previousSummary, FeedbackStatus previousStatus, FeedbackStatus newStatus
    ) {
        this.candidateFeedbackId = candidateFeedbackId;
        this.editedByUserId = editedByUserId;
        this.previousStrengths = previousStrengths;
        this.previousGrowthAreas = previousGrowthAreas;
        this.previousSummary = previousSummary;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        editedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public UUID getCandidateFeedbackId() {
        return candidateFeedbackId;
    }

    public UUID getEditedByUserId() {
        return editedByUserId;
    }

    public String getPreviousStrengths() {
        return previousStrengths;
    }

    public String getPreviousGrowthAreas() {
        return previousGrowthAreas;
    }

    public String getPreviousSummary() {
        return previousSummary;
    }

    public FeedbackStatus getPreviousStatus() {
        return previousStatus;
    }

    public FeedbackStatus getNewStatus() {
        return newStatus;
    }

    public OffsetDateTime getEditedAt() {
        return editedAt;
    }
}
