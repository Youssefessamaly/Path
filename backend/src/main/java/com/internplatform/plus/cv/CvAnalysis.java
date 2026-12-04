package com.internplatform.plus.cv;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** A cached analysis snapshot — see CvIntelligenceService for the fingerprint-based
 *  regenerate-only-when-changed logic. Rows are never updated in place; a new analysis is a
 *  new row, so history is implicitly preserved (most recent = current). */
@Entity
@Table(name = "plus_cv_analyses")
public class CvAnalysis {

    @Id
    private UUID id;

    @Column(name = "intern_profile_id", nullable = false)
    private UUID internProfileId;

    @Column(name = "evidence_fingerprint", nullable = false, length = 64)
    private String evidenceFingerprint;

    @Column(name = "analysis_json", length = 8000)
    private String analysisJson;

    @Column(name = "model_version", nullable = false, length = 50)
    private String modelVersion;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected CvAnalysis() {
    }

    public CvAnalysis(UUID internProfileId, String evidenceFingerprint, String analysisJson, String modelVersion) {
        this.internProfileId = internProfileId;
        this.evidenceFingerprint = evidenceFingerprint;
        this.analysisJson = analysisJson;
        this.modelVersion = modelVersion;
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

    public UUID getInternProfileId() {
        return internProfileId;
    }

    public String getEvidenceFingerprint() {
        return evidenceFingerprint;
    }

    public String getAnalysisJson() {
        return analysisJson;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
