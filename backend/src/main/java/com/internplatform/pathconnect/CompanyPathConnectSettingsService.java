package com.internplatform.pathconnect;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Owner-only, approval-gated (via CompanyAccessResolver.requireOwner) — a company must be
 *  APPROVED before it can turn PATH Connect on, same bar as every other marketplace-facing
 *  company feature. */
@Service
public class CompanyPathConnectSettingsService {

    private final PathConnectCompanySettingsRepository settingsRepository;
    private final CompanyAccessResolver companyAccessResolver;

    public CompanyPathConnectSettingsService(
            PathConnectCompanySettingsRepository settingsRepository,
            CompanyAccessResolver companyAccessResolver
    ) {
        this.settingsRepository = settingsRepository;
        this.companyAccessResolver = companyAccessResolver;
    }

    @Transactional(readOnly = true)
    public PathConnectCompanySettingsResponse getSettings(UUID userId) {
        CompanyContext context = companyAccessResolver.requireOwner(userId);
        return settingsRepository.findByCompanyProfileId(context.companyProfileId())
                .map(PathConnectCompanySettingsResponse::from)
                .orElseGet(() -> PathConnectCompanySettingsResponse.unconfigured(context.companyProfileId()));
    }

    @Transactional
    public PathConnectCompanySettingsResponse updateSettings(UUID userId, PathConnectCompanySettingsUpdateRequest request) {
        CompanyContext context = companyAccessResolver.requireOwner(userId);

        PathConnectCompanySettings settings = settingsRepository.findByCompanyProfileId(context.companyProfileId())
                .orElseGet(() -> new PathConnectCompanySettings(
                        context.companyProfileId(), request.enabled(), request.monthlyRequestCapacity()));
        settings.update(request.enabled(), request.monthlyRequestCapacity());

        return PathConnectCompanySettingsResponse.from(settingsRepository.saveAndFlush(settings));
    }
}
