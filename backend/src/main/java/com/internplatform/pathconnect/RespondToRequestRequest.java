package com.internplatform.pathconnect;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RespondToRequestRequest(
        @NotNull RequestStatus status,
        @Size(max = 1000) String responseMessage
) {
}
