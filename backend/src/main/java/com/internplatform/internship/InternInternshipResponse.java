package com.internplatform.internship;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record InternInternshipResponse(
        UUID id,
        String companyName,
        String companyLogoUrl,
        String title,
        String description,
        String location,
        WorkMode workMode,
        LocalDate applicationDeadline,
        LocalDate startDate,
        Integer durationMonths,
        InternshipStatus status,
        List<InternshipSkillResponse> skills,
        List<String> targetMajors,
        Integer minimumAcademicYear,
        List<String> allowedUniversities,
        List<String> allowedMajors,
        ApplicationMethod applicationMethod,
        String externalApplicationUrl,
        int relevancePercentage,
        int matchedSkillCount,
        int totalRequiredSkillCount,
        List<InternshipSkillResponse> matchedSkills,
        boolean majorMatch,
        boolean favorited,
        /** Whether THIS caller currently satisfies allowedUniversities/allowedMajors — shown
         *  so a student sees eligibility criteria before applying, per the product requirement
         *  that browsing stays available even when ineligible. Null reason means eligible. */
        boolean eligible,
        String ineligibilityReason,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
