package com.internplatform.admin.pathconnect;

import com.internplatform.admin.audit.AdminAuditLogger;
import com.internplatform.admin.audit.AdminAuditOutcome;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.pathconnect.PathConnectReport;
import com.internplatform.pathconnect.PathConnectReportRepository;
import com.internplatform.pathconnect.PathConnectRepresentative;
import com.internplatform.pathconnect.PathConnectRepresentativeRepository;
import com.internplatform.pathconnect.ReportStatus;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Reads path_connect_reports directly — real end-user reports, deliberately NOT routed through
 * admin_moderation_flags (see that table's migration comment and PathConnectReport's own
 * Javadoc for why). Every review/revoke action still lands in the existing admin_audit_log via
 * AdminAuditLogger, so AuditLogPage shows it for free with no changes to that page.
 */
@Service
public class AdminPathConnectReportService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String AUDIT_TARGET_TYPE = "USER";

    private final PathConnectReportRepository reportRepository;
    private final PathConnectRepresentativeRepository representativeRepository;
    private final UserRepository userRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final AdminAuditLogger auditLogger;

    public AdminPathConnectReportService(
            PathConnectReportRepository reportRepository,
            PathConnectRepresentativeRepository representativeRepository,
            UserRepository userRepository,
            CompanyProfileRepository companyProfileRepository,
            AdminAuditLogger auditLogger
    ) {
        this.reportRepository = reportRepository;
        this.representativeRepository = representativeRepository;
        this.userRepository = userRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public Page<AdminPathConnectReportResponse> listReports(ReportStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return reportRepository.search(status, pageable).map(this::toResponse);
    }

    @Transactional
    public AdminPathConnectReportResponse review(UUID reportId, AdminReviewReportRequest request, UUID actingAdminId) {
        if (request.status() == ReportStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status must be REVIEWED or DISMISSED");
        }

        PathConnectReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
        if (report.getStatus() != ReportStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This report has already been reviewed");
        }

        PathConnectRepresentative representative = representativeRepository
                .findById(report.getReportedRepresentativeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Representative not found"));

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        report.review(actingAdminId, request.status(), request.resolutionNote(), now);
        PathConnectReport savedReport = reportRepository.save(report);

        auditLogger.record(actingAdminId, "PATH_CONNECT_REPORT_REVIEWED", AUDIT_TARGET_TYPE, representative.getUserId(),
                AdminAuditOutcome.SUCCESS, Map.of("reportId", reportId.toString(), "decision", request.status().name()));

        if (request.shouldRevokeRepresentative()) {
            representative.revoke(now);
            representativeRepository.save(representative);
            auditLogger.record(actingAdminId, "PATH_CONNECT_REPRESENTATIVE_REVOKED", AUDIT_TARGET_TYPE,
                    representative.getUserId(), AdminAuditOutcome.SUCCESS, Map.of("reportId", reportId.toString()));
        }

        return toResponse(savedReport);
    }

    private AdminPathConnectReportResponse toResponse(PathConnectReport report) {
        PathConnectRepresentative representative = representativeRepository
                .findById(report.getReportedRepresentativeId()).orElse(null);
        String companyName = representative != null
                ? companyProfileRepository.findById(representative.getCompanyProfileId())
                        .map(CompanyProfile::getCompanyName).orElse(null)
                : null;

        return new AdminPathConnectReportResponse(
                report.getId(),
                emailOf(report.getReporterUserId()),
                report.getReportedRepresentativeId(),
                representative != null ? representative.getDisplayName() : null,
                companyName,
                report.getRequestId(),
                report.getReason(),
                report.getDetails(),
                report.getStatus(),
                emailOf(report.getReviewedByAdminId()),
                report.getReviewedAt(),
                report.getResolutionNote(),
                report.getCreatedAt()
        );
    }

    private String emailOf(UUID userId) {
        return userId == null ? null : userRepository.findById(userId).map(User::getEmail).orElse(null);
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
