package com.internplatform.internship;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InternshipCreateRequest(

        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title must be at most 200 characters")
        String title,

        @NotBlank(message = "Description is required")
        @Size(max = 5000, message = "Description must be at most 5000 characters")
        String description,

        @NotBlank(message = "Location is required")
        @Size(max = 200, message = "Location must be at most 200 characters")
        String location,

        @NotNull(message = "Work mode is required")
        WorkMode workMode,

        @NotNull(message = "Application deadline is required")
        @FutureOrPresent(message = "Application deadline must not be in the past")
        LocalDate applicationDeadline,

        LocalDate startDate,

        @Min(value = 1, message = "Duration must be between 1 and 24 months")
        @Max(value = 24, message = "Duration must be between 1 and 24 months")
        Integer durationMonths,

        @NotEmpty(message = "At least one skill is required")
        List<UUID> skillIds,

        @Size(max = 10, message = "At most 10 target majors are allowed")
        List<String> targetMajors,

        @Min(value = 1, message = "Minimum academic year must be between 1 and 6")
        @Max(value = 6, message = "Minimum academic year must be between 1 and 6")
        Integer minimumAcademicYear,

        /** Optional eligibility gate (V48) — null/empty means open to every university. Not a
         *  PATH Plus feature; applies equally to free and Plus students. */
        @Size(max = 20, message = "At most 20 allowed universities are allowed")
        List<String> allowedUniversities,

        /** Optional eligibility gate (V48) — null/empty means open to every major. Deliberately
         *  separate from targetMajors (feed-scoring only, never blocks an application). */
        @Size(max = 10, message = "At most 10 allowed majors are allowed")
        List<String> allowedMajors,

        @NotNull(message = "Application method is required")
        ApplicationMethod applicationMethod,

        /**
         * Required (and format-validated) only when applicationMethod is EXTERNAL; must be
         * null/blank for INTERNAL, where a blank value is accepted and silently stored as null
         * rather than rejected. That blank-tolerant, method-dependent pairing can't be
         * expressed with annotations alone (a @Pattern would reject "" even for INTERNAL), so
         * InternshipService validates this field entirely — see resolveExternalApplicationUrl.
         */
        String externalApplicationUrl

) {
}
