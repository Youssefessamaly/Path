package com.internplatform.pathconnect;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Access enforced by SecurityConfig's /api/v1/company/** matcher plus
 *  CompanyAccessResolver.requireOwner inside the service (OWNER + APPROVED). */
@RestController
@RequestMapping("/api/v1/company/path-connect/settings")
public class CompanyPathConnectSettingsController {

    private final CompanyPathConnectSettingsService settingsService;

    public CompanyPathConnectSettingsController(CompanyPathConnectSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public PathConnectCompanySettingsResponse getSettings(@AuthenticationPrincipal Jwt jwt) {
        return settingsService.getSettings(currentUserId(jwt));
    }

    @PutMapping
    public PathConnectCompanySettingsResponse updateSettings(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PathConnectCompanySettingsUpdateRequest request
    ) {
        return settingsService.updateSettings(currentUserId(jwt), request);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
