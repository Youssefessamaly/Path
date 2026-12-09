package com.internplatform.internshipapplication;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * One submitted answer. Deliberately carries no question text/type/required/order — those
 * always come from the server-side InternshipApplicationQuestion record, never the client,
 * and are validated/snapshotted in InternshipApplicationService.
 */
public record InternshipApplicationAnswerRequest(

        @NotNull(message = "questionId is required")
        UUID questionId,

        /** SHORT_TEXT/LONG_TEXT answer text. Ignored for a MULTIPLE_CHOICE question — use
         *  optionId instead. */
        String answer,

        /** The selected InternshipApplicationQuestionOption id, for a MULTIPLE_CHOICE question
         *  only — must belong to that exact question (checked in InternshipApplicationService).
         *  Ignored for SHORT_TEXT/LONG_TEXT. */
        UUID optionId

) {
}
