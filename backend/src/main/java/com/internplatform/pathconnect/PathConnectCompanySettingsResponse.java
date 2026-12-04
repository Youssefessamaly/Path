package com.internplatform.pathconnect;

import java.util.UUID;

public record PathConnectCompanySettingsResponse(
        UUID companyProfileId,
        boolean enabled,
        int monthlyRequestCapacity
) {

    static final int DEFAULT_MONTHLY_REQUEST_CAPACITY = 50;

    static PathConnectCompanySettingsResponse unconfigured(UUID companyProfileId) {
        return new PathConnectCompanySettingsResponse(companyProfileId, false, DEFAULT_MONTHLY_REQUEST_CAPACITY);
    }

    static PathConnectCompanySettingsResponse from(PathConnectCompanySettings settings) {
        return new PathConnectCompanySettingsResponse(
                settings.getCompanyProfileId(), settings.isEnabled(), settings.getMonthlyRequestCapacity());
    }
}
