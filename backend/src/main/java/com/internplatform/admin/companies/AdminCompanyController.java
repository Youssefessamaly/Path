package com.internplatform.admin.companies;

import com.internplatform.admin.internships.AdminInternshipListItemResponse;
import com.internplatform.companyprofile.ApprovalStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;

/**
 * ADMIN-only full company roster and oversight. Access is enforced entirely by SecurityConfig
 * (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")). See AdminCompanyRequestController
 * for the separate PENDING-review workflow this does not touch.
 */
@RestController
@RequestMapping("/api/v1/admin/companies")
public class AdminCompanyController {

    private final AdminCompanyService adminCompanyService;

    public AdminCompanyController(AdminCompanyService adminCompanyService) {
        this.adminCompanyService = adminCompanyService;
    }

    @GetMapping
    public Page<AdminCompanyListItemResponse> listCompanies(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return adminCompanyService.listCompanies(parseStatus(status), search, page, size);
    }

    @GetMapping("/{companyProfileId}")
    public AdminCompanyDetailResponse getCompany(@PathVariable UUID companyProfileId) {
        return adminCompanyService.getCompany(companyProfileId);
    }

    @GetMapping("/{companyProfileId}/internships")
    public Page<AdminInternshipListItemResponse> getCompanyInternships(
            @PathVariable UUID companyProfileId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return adminCompanyService.getCompanyInternships(companyProfileId, page, size);
    }

    @PatchMapping("/{companyProfileId}/status")
    public AdminCompanyDetailResponse updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID companyProfileId,
            @Valid @RequestBody AdminCompanyStatusUpdateRequest request
    ) {
        return adminCompanyService.setApprovalStatus(companyProfileId, request.status(), currentUserId(jwt));
    }

    private ApprovalStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ApprovalStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
