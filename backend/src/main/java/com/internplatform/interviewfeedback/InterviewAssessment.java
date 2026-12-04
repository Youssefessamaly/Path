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

/** Internal-only — never surfaced to any intern-facing DTO. See CandidateFeedback (V43) for the
 *  separate, explicitly publishable candidate-facing content; the two are intentionally
 *  different entities so there is no shared field a future change could accidentally leak
 *  across. */
@Entity
@Table(name = "interview_feedback_assessments")
public class InterviewAssessment {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_rating", length = 20)
    private OverallRating overallRating;

    @Column(name = "structured_scores_json", length = 4000)
    private String structuredScoresJson;

    @Column(name = "internal_notes", length = 4000)
    private String internalNotes;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected InterviewAssessment() {
    }

    public InterviewAssessment(UUID sessionId) {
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

    public void update(OverallRating overallRating, String structuredScoresJson, String internalNotes) {
        this.overallRating = overallRating;
        this.structuredScoresJson = structuredScoresJson;
        this.internalNotes = internalNotes;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public OverallRating getOverallRating() {
        return overallRating;
    }

    public String getStructuredScoresJson() {
        return structuredScoresJson;
    }

    public String getInternalNotes() {
        return internalNotes;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
