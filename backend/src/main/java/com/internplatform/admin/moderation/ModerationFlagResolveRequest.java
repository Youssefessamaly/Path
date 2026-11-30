package com.internplatform.admin.moderation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModerationFlagResolveRequest(
        @NotBlank(message = "resolutionNote is required")
        @Size(max = 2000, message = "resolutionNote must be at most 2000 characters")
        String resolutionNote
) {
}
