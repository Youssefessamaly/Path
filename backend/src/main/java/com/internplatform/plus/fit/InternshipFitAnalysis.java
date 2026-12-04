package com.internplatform.plus.fit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Unique per (internProfileId, internshipId) — unlike CvAnalysis, this IS updated in place on
 *  a cache miss rather than accumulating history rows, since a fit analysis only ever makes
 *  sense as "the current answer for this intern+internship pair". */
@Entity
@Table(name = "plus_internship_fit_analyses")
public class InternshipFitAnalysis {

    @Id
    private UUID id;

    @Column(name = "intern_profile_id", nullable = false)
    private UUID internProfileId;

    @Column(name = "internship_id", nullable = false)
    private UUID internshipId;

    @Column(name = "fit_score")
    private Integer fitScore;

    @Column(name = "analysis_json", length = 4000)
    private String analysisJson;

    @Column(name = "evidence_fingerprint", nullable = false, length = 64)
    private String evidenceFingerprint;

    @Column(name = "model_version", nullable = false, length = 50)
    private String modelVersion;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected InternshipFitAnalysis() {
    }

    public InternshipFitAnalysis(UUID internProfileId, UUID internshipId) {
        this.internProfileId = internProfileId;
        this.internshipId = internshipId;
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

    public void update(Integer fitScore, String analysisJson, String evidenceFingerprint, String modelVersion) {
        this.fitScore = fitScore;
        this.analysisJson = analysisJson;
        this.evidenceFingerprint = evidenceFingerprint;
        this.modelVersion = modelVersion;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInternProfileId() {
        return internProfileId;
    }

    public UUID getInternshipId() {
        return internshipId;
    }

    public Integer getFitScore() {
        return fitScore;
    }

    public String getAnalysisJson() {
        return analysisJson;
    }

    public String getEvidenceFingerprint() {
        return evidenceFingerprint;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
