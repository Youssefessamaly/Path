package com.internplatform.internshipapplication;

import java.util.UUID;

public record InternshipApplicationQuestionOptionResponse(
        UUID id,
        String optionText,
        int displayOrder
) {
}
