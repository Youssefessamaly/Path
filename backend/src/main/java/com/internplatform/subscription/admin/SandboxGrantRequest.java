package com.internplatform.subscription.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record SandboxGrantRequest(
        @NotNull UUID userId,
        @NotBlank String productId,
        @Positive Integer durationDays,
        String note
) {
}
