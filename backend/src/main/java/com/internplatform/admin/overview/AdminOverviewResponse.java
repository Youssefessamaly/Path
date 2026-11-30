package com.internplatform.admin.overview;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Real, database-backed platform statistics for the admin dashboard. Every count here comes
 * from an actual aggregation query (see AdminOverviewService) — nothing on this record is a
 * placeholder or an estimate.
 */
public record AdminOverviewResponse(
        int timeRangeDays,

        long totalUsers,
        long totalInterns,
        long totalCompanies,

        long totalInternships,
        long activeInternships,
        long closedInternships,

        long totalApplications,
        long acceptedApplications,
        long rejectedApplications,
        long pendingApplications,

        long recentRegistrations,
        long recentInternshipPostings,
        long recentApplications,

        long pendingCompanyApprovals,
        long internshipsPastDeadlineStillOpen,

        List<RecentUser> recentUserList,
        List<RecentInternship> recentInternshipList,
        List<RecentApplication> recentApplicationList
) {

    public record RecentUser(UUID id, String email, String role, OffsetDateTime createdAt) {
    }

    public record RecentInternship(
            UUID id, String title, String companyName, String status, OffsetDateTime createdAt) {
    }

    public record RecentApplication(
            UUID id, String internshipTitle, String companyName, String status, OffsetDateTime appliedAt) {
    }
}
