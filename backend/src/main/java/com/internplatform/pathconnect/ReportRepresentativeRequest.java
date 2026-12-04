package com.internplatform.pathconnect;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ReportRepresentativeRequest(
        @NotNull UUID representativeId,
        UUID requestId,
        @NotNull ReportReason reason,
        @Size(max = 1000) String details
) {
}
