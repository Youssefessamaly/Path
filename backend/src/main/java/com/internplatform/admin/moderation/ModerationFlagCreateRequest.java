package com.internplatform.admin.moderation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ModerationFlagCreateRequest(
        @NotNull(message = "targetType is required")
        ModerationTargetType targetType,

        @NotNull(message = "targetId is required")
        UUID targetId,

        @NotBlank(message = "note is required")
        @Size(max = 2000, message = "note must be at most 2000 characters")
        String note
) {
}
