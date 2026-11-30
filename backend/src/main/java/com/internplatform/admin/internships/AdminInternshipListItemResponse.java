package com.internplatform.admin.internships;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Shared lightweight internship row used both by Company Management's "internships posted by
 *  this company" list and by Internship Management's own listing — a full detail view (with
 *  skills, target majors, etc.) is a separate response, not this one. */
public record AdminInternshipListItemResponse(
        UUID id,
        UUID companyProfileId,
        String companyName,
        String title,
        String status,
        LocalDate applicationDeadline,
        long applicationCount,
        OffsetDateTime createdAt
) {
}
