package com.internplatform.admin.applications;

import com.internplatform.internshipapplication.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;

/**
 * ADMIN-only, read-only application visibility across the whole platform. Access is enforced
 * entirely by SecurityConfig (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")). There is
 * deliberately no endpoint here that changes an application's status — see AdminApplicationService.
 */
@RestController
@RequestMapping("/api/v1/admin/applications")
public class AdminApplicationController {

    private final AdminApplicationService adminApplicationService;

    public AdminApplicationController(AdminApplicationService adminApplicationService) {
        this.adminApplicationService = adminApplicationService;
    }

    @GetMapping
    public Page<AdminApplicationListItemResponse> listApplications(
            @RequestParam(required = false) UUID internshipId,
            @RequestParam(required = false) UUID internProfileId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return adminApplicationService.listApplications(internshipId, internProfileId, parseStatus(status), page, size);
    }

    @GetMapping("/{applicationId}")
    public AdminApplicationDetailResponse getApplication(@PathVariable UUID applicationId) {
        return adminApplicationService.getApplication(applicationId);
    }

    private ApplicationStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ApplicationStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }
}
