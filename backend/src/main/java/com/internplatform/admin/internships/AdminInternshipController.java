package com.internplatform.admin.internships;

import com.internplatform.internship.InternshipStatus;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;

/**
 * ADMIN-only internship oversight. Access is enforced entirely by SecurityConfig
 * (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")) — see AdminCompanyRequestController
 * for the same convention.
 */
@RestController
@RequestMapping("/api/v1/admin/internships")
public class AdminInternshipController {

    private final AdminInternshipService adminInternshipService;

    public AdminInternshipController(AdminInternshipService adminInternshipService) {
        this.adminInternshipService = adminInternshipService;
    }

    @GetMapping
    public Page<AdminInternshipListItemResponse> listInternships(
            @RequestParam(required = false) UUID companyProfileId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return adminInternshipService.listInternships(companyProfileId, parseStatus(status), search, page, size);
    }

    @GetMapping("/{internshipId}")
    public AdminInternshipDetailResponse getInternship(@PathVariable UUID internshipId) {
        return adminInternshipService.getInternship(internshipId);
    }

    @PatchMapping("/{internshipId}/close")
    public AdminInternshipDetailResponse closeInternship(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID internshipId
    ) {
        return adminInternshipService.closeInternship(internshipId, currentUserId(jwt));
    }

    private InternshipStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return InternshipStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
