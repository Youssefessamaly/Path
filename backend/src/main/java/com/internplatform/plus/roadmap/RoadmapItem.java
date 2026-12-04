package com.internplatform.plus.roadmap;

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
 * sourceReferenceId is deliberately not FK-constrained — it points into a different table
 * depending on sourceType: null for CV_GAP, an interviewfeedback.CandidateFeedback id for
 * INTERVIEW_FEEDBACK, an internship.Internship id for INTERNSHIP_FIT. See RoadmapService for
 * how each type is produced.
 *
 * status is the one field RoadmapService.refresh() never overwrites on an existing row — a
 * refresh only ever ADDS newly-discovered items (deduplicated by (internProfileId, sourceType,
 * skillId, sourceReferenceId)); it never deletes or resets an item the student has already
 * marked IN_PROGRESS/DONE/DISMISSED, even if the underlying gap it was created from has since
 * closed.
 */
@Entity
@Table(name = "plus_skill_roadmap_items")
public class RoadmapItem {

    @Id
    private UUID id;

    @Column(name = "intern_profile_id", nullable = false)
    private UUID internProfileId;

    @Column(name = "skill_id")
    private UUID skillId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private RoadmapSourceType sourceType;

    @Column(name = "source_reference_id")
    private UUID sourceReferenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RoadmapItemStatus status = RoadmapItemStatus.TODO;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected RoadmapItem() {
    }

    public RoadmapItem(
            UUID internProfileId, UUID skillId, String title, String description,
            RoadmapSourceType sourceType, UUID sourceReferenceId
    ) {
        this.internProfileId = internProfileId;
        this.skillId = skillId;
        this.title = title;
        this.description = description;
        this.sourceType = sourceType;
        this.sourceReferenceId = sourceReferenceId;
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

    public void updateStatus(RoadmapItemStatus status) {
        this.status = status;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInternProfileId() {
        return internProfileId;
    }

    public UUID getSkillId() {
        return skillId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public RoadmapSourceType getSourceType() {
        return sourceType;
    }

    public UUID getSourceReferenceId() {
        return sourceReferenceId;
    }

    public RoadmapItemStatus getStatus() {
        return status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
