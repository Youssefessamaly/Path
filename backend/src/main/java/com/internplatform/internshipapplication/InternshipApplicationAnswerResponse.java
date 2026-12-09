package com.internplatform.internshipapplication;

import java.util.UUID;

public record InternshipApplicationAnswerResponse(
        UUID questionId,
        String questionText,
        ApplicationQuestionType questionType,
        boolean required,
        int displayOrder,
        String answer,
        /** The selected option's id, for a MULTIPLE_CHOICE answer only — lets a reviewing UI
         *  highlight the exact chosen option rather than matching on `answer` text alone.
         *  Always null for SHORT_TEXT/LONG_TEXT. */
        UUID selectedOptionId
) {
}
