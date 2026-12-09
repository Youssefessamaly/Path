package com.internplatform.internshipapplication;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record InternshipApplicationQuestionResponse(
        UUID id,
        UUID internshipId,
        String questionText,
        ApplicationQuestionType questionType,
        boolean required,
        int displayOrder,
        /** Always empty for SHORT_TEXT/LONG_TEXT; 2-10 entries, in display order, for
         *  MULTIPLE_CHOICE. */
        List<InternshipApplicationQuestionOptionResponse> options,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
