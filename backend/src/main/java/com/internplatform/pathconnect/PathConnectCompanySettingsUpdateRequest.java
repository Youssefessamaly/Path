package com.internplatform.pathconnect;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PathConnectCompanySettingsUpdateRequest(
        @NotNull Boolean enabled,
        @NotNull @Min(1) @Max(1000) Integer monthlyRequestCapacity
) {
}
