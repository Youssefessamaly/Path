package com.internplatform.interviewfeedback;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** companyProfileId is denormalized from the application's internship — see this migration's
 *  own comment. Deliberately independent of internship_applications.status: a session existing
 *  here never overrides or duplicates the application's own public APPLIED/ACCEPTED/REJECTED
 *  outcome, same invariant as ats_application_states. */
@Entity
@Table(name = "interview_feedback_sessions")
public class InterviewSession {

    @Id
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "company_profile_id", nullable = false)
    private UUID companyProfileId;

    @Column(name = "interviewer_user_id")
    private UUID interviewerUserId;

    @Column(name = "stage_id")
    private UUID stageId;

    @Column(name = "scheduled_at", nullable = false)
    private OffsetDateTime scheduledAt;

    @Column(name = "conducted_at")
    private OffsetDateTime conductedAt;

    @Column(name = "created_by_user_id", nullable = false)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected InterviewSession() {
    }

    public InterviewSession(
            UUID applicationId, UUID companyProfileId, UUID interviewerUserId, UUID stageId,
            OffsetDateTime scheduledAt, UUID createdByUserId
    ) {
        this.applicationId = applicationId;
        this.companyProfileId = companyProfileId;
        this.interviewerUserId = interviewerUserId;
        this.stageId = stageId;
        this.scheduledAt = scheduledAt;
        this.createdByUserId = createdByUserId;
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

    public void markConducted(OffsetDateTime conductedAt) {
        this.conductedAt = conductedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getCompanyProfileId() {
        return companyProfileId;
    }

    public UUID getInterviewerUserId() {
        return interviewerUserId;
    }

    public UUID getStageId() {
        return stageId;
    }

    public OffsetDateTime getScheduledAt() {
        return scheduledAt;
    }

    public OffsetDateTime getConductedAt() {
        return conductedAt;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
