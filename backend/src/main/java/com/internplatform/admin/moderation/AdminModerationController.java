package com.internplatform.admin.moderation;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;

/**
 * ADMIN-only moderation flags. Access is enforced entirely by SecurityConfig
 * (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")) — see AdminCompanyRequestController
 * for the same convention. See AdminModerationService for why this is an admin-raised flag, not
 * a representation of an end-user report.
 */
@RestController
@RequestMapping("/api/v1/admin/moderation-flags")
public class AdminModerationController {

    private final AdminModerationService adminModerationService;

    public AdminModerationController(AdminModerationService adminModerationService) {
        this.adminModerationService = adminModerationService;
    }

    @GetMapping
    public Page<ModerationFlagResponse> listFlags(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return adminModerationService.listFlags(parseStatus(status), page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ModerationFlagResponse createFlag(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ModerationFlagCreateRequest request
    ) {
        return adminModerationService.createFlag(request, currentUserId(jwt));
    }

    @PatchMapping("/{flagId}/resolve")
    public ModerationFlagResponse resolveFlag(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID flagId,
            @Valid @RequestBody ModerationFlagResolveRequest request
    ) {
        return adminModerationService.resolveFlag(flagId, request, currentUserId(jwt));
    }

    private ModerationFlagStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ModerationFlagStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
