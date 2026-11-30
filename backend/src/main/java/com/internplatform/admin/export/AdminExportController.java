package com.internplatform.admin.export;

import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internshipapplication.ApplicationStatus;
import com.internplatform.user.Role;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * ADMIN-only CSV export of the four main admin list views. Access is enforced entirely by
 * SecurityConfig (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")) — see
 * AdminCompanyRequestController for the same convention. Every export honors the same filters
 * its corresponding list endpoint accepts, so an export is never broader than what the admin
 * was already authorized to browse.
 */
@RestController
@RequestMapping("/api/v1/admin/export")
public class AdminExportController {

    private final AdminExportService adminExportService;

    public AdminExportController(AdminExportService adminExportService) {
        this.adminExportService = adminExportService;
    }

    @GetMapping("/users.csv")
    public ResponseEntity<byte[]> exportUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String search
    ) {
        return csvResponse("path-users.csv", adminExportService.exportUsers(parseRole(role), enabled, search));
    }

    @GetMapping("/companies.csv")
    public ResponseEntity<byte[]> exportCompanies(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search
    ) {
        return csvResponse("path-companies.csv", adminExportService.exportCompanies(parseApprovalStatus(status), search));
    }

    @GetMapping("/internships.csv")
    public ResponseEntity<byte[]> exportInternships(
            @RequestParam(required = false) UUID companyProfileId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search
    ) {
        return csvResponse("path-internships.csv",
                adminExportService.exportInternships(companyProfileId, parseInternshipStatus(status), search));
    }

    @GetMapping("/applications.csv")
    public ResponseEntity<byte[]> exportApplications(
            @RequestParam(required = false) UUID internshipId,
            @RequestParam(required = false) UUID internProfileId,
            @RequestParam(required = false) String status
    ) {
        return csvResponse("path-applications.csv",
                adminExportService.exportApplications(internshipId, internProfileId, parseApplicationStatus(status)));
    }

    private ResponseEntity<byte[]> csvResponse(String filename, String csv) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(csv.getBytes(StandardCharsets.UTF_8), headers, HttpStatus.OK);
    }

    private Role parseRole(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Role.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role: " + raw);
        }
    }

    private ApprovalStatus parseApprovalStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ApprovalStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }

    private InternshipStatus parseInternshipStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return InternshipStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }

    private ApplicationStatus parseApplicationStatus(String raw) {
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
