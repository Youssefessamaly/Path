package com.internplatform.admin.internships;

import com.internplatform.internship.InternshipSkillResponse;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminInternshipDetailResponse(
        UUID id,
        UUID companyProfileId,
        String companyName,
        String companyApprovalStatus,
        String title,
        String description,
        String location,
        String workMode,
        LocalDate applicationDeadline,
        LocalDate startDate,
        Integer durationMonths,
        String status,
        String applicationMethod,
        String externalApplicationUrl,
        List<InternshipSkillResponse> skills,
        List<String> targetMajors,
        Integer minimumAcademicYear,
        long applicationCount,
        boolean pastDeadlineStillOpen,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
