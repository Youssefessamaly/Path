package com.internplatform.admin.applications;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Deliberately omits the CV's storage key and does not expose any way to download/view its
 * content — only cvFileName (metadata, not content) is included. An admin reviewing an
 * application dispute needs to know a CV was submitted, not read it; actual CV content access
 * is not implemented in this increment (see the Platform rule against bypassing backend-
 * mediated file access and against unnecessary exposure of personal data).
 */
public record AdminApplicationDetailResponse(
        UUID id,
        UUID internshipId,
        String internshipTitle,
        UUID companyProfileId,
        String companyName,
        UUID internProfileId,
        String applicantName,
        String applicantEmail,
        String status,
        String coverLetter,
        String interestReason,
        String linkedinUrl,
        String portfolioUrl,
        String cvFileName,
        OffsetDateTime cvUploadedAt,
        boolean aiAnalysisConsent,
        OffsetDateTime appliedAt,
        OffsetDateTime updatedAt
) {
}
