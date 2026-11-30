package com.internplatform.admin.export;

import com.internplatform.admin.applications.AdminApplicationListItemResponse;
import com.internplatform.admin.applications.AdminApplicationService;
import com.internplatform.admin.companies.AdminCompanyListItemResponse;
import com.internplatform.admin.companies.AdminCompanyService;
import com.internplatform.admin.internships.AdminInternshipListItemResponse;
import com.internplatform.admin.internships.AdminInternshipService;
import com.internplatform.admin.users.AdminUserListItemResponse;
import com.internplatform.admin.users.AdminUserService;
import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internshipapplication.ApplicationStatus;
import com.internplatform.user.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * CSV export for the four main admin list views. Reuses each area's existing, already-tested
 * list query (same filters a UI user would apply) rather than a separate unbounded crawl —
 * capped at MAX_EXPORT_ROWS per the Platform rule against reading entire large tables into
 * memory just to build a report. An export beyond that cap is intentionally out of scope for
 * this increment; a background/streaming export would be the right next step if ever needed.
 */
@Service
public class AdminExportService {

    private static final int MAX_EXPORT_ROWS = 5000;

    private final AdminUserService adminUserService;
    private final AdminCompanyService adminCompanyService;
    private final AdminInternshipService adminInternshipService;
    private final AdminApplicationService adminApplicationService;

    public AdminExportService(
            AdminUserService adminUserService,
            AdminCompanyService adminCompanyService,
            AdminInternshipService adminInternshipService,
            AdminApplicationService adminApplicationService
    ) {
        this.adminUserService = adminUserService;
        this.adminCompanyService = adminCompanyService;
        this.adminInternshipService = adminInternshipService;
        this.adminApplicationService = adminApplicationService;
    }

    @Transactional(readOnly = true)
    public String exportUsers(Role role, Boolean enabled, String search) {
        List<AdminUserListItemResponse> rows =
                adminUserService.listUsers(role, enabled, search, 0, MAX_EXPORT_ROWS).getContent();

        List<String> csvRows = rows.stream()
                .map(u -> CsvSupport.row(u.id(), u.email(), u.role(), u.enabled(), u.createdAt()))
                .toList();

        return CsvSupport.document(new String[] {"id", "email", "role", "enabled", "createdAt"}, csvRows);
    }

    @Transactional(readOnly = true)
    public String exportCompanies(ApprovalStatus status, String search) {
        List<AdminCompanyListItemResponse> rows =
                adminCompanyService.listCompanies(status, search, 0, MAX_EXPORT_ROWS).getContent();

        List<String> csvRows = rows.stream()
                .map(c -> CsvSupport.row(
                        c.companyProfileId(), c.userId(), c.companyName(), c.email(),
                        c.industry(), c.approvalStatus(), c.onboardingCompleted(), c.createdAt()))
                .toList();

        return CsvSupport.document(
                new String[] {"companyProfileId", "userId", "companyName", "email", "industry",
                        "approvalStatus", "onboardingCompleted", "createdAt"},
                csvRows);
    }

    @Transactional(readOnly = true)
    public String exportInternships(UUID companyProfileId, InternshipStatus status, String search) {
        List<AdminInternshipListItemResponse> rows = adminInternshipService
                .listInternships(companyProfileId, status, search, 0, MAX_EXPORT_ROWS)
                .getContent();

        List<String> csvRows = rows.stream()
                .map(i -> CsvSupport.row(
                        i.id(), i.companyProfileId(), i.companyName(), i.title(), i.status(),
                        i.applicationDeadline(), i.applicationCount(), i.createdAt()))
                .toList();

        return CsvSupport.document(
                new String[] {"id", "companyProfileId", "companyName", "title", "status",
                        "applicationDeadline", "applicationCount", "createdAt"},
                csvRows);
    }

    @Transactional(readOnly = true)
    public String exportApplications(UUID internshipId, UUID internProfileId, ApplicationStatus status) {
        List<AdminApplicationListItemResponse> rows = adminApplicationService
                .listApplications(internshipId, internProfileId, status, 0, MAX_EXPORT_ROWS)
                .getContent();

        List<String> csvRows = rows.stream()
                .map(a -> CsvSupport.row(
                        a.id(), a.internshipId(), a.internshipTitle(), a.companyProfileId(), a.companyName(),
                        a.internProfileId(), a.applicantName(), a.applicantEmail(), a.status(), a.appliedAt()))
                .toList();

        return CsvSupport.document(
                new String[] {"id", "internshipId", "internshipTitle", "companyProfileId", "companyName",
                        "internProfileId", "applicantName", "applicantEmail", "status", "appliedAt"},
                csvRows);
    }
}
