package com.internplatform.admin.pathconnect;

import com.internplatform.pathconnect.ReportStatus;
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

/** ADMIN-only — access enforced entirely by SecurityConfig's existing /api/v1/admin/**
 *  matcher, same convention as AdminModerationController. */
@RestController
@RequestMapping("/api/v1/admin/path-connect-reports")
public class AdminPathConnectReportController {

    private final AdminPathConnectReportService reportService;

    public AdminPathConnectReportController(AdminPathConnectReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public Page<AdminPathConnectReportResponse> listReports(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return reportService.listReports(parseStatus(status), page, size);
    }

    @PatchMapping("/{reportId}/review")
    public AdminPathConnectReportResponse review(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID reportId,
            @Valid @RequestBody AdminReviewReportRequest request
    ) {
        return reportService.review(reportId, request, currentUserId(jwt));
    }

    private ReportStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ReportStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + raw);
        }
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
