package com.internplatform.admin.overview;

import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internshipapplication.ApplicationStatus;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Backs the admin dashboard with real aggregation queries only — every number here is a COUNT
 * or a small bounded list from the database, never a full-table scan held in memory (see each
 * repository method this calls: InternshipRepository/InternshipApplicationRepository/
 * UserRepository/CompanyProfileRepository all use count* or paged queries).
 */
@Service
public class AdminOverviewService {

    private static final int RECENT_ITEMS_LIMIT = 5;

    private final UserRepository userRepository;
    private final InternshipRepository internshipRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final CompanyProfileRepository companyProfileRepository;

    public AdminOverviewService(
            UserRepository userRepository,
            InternshipRepository internshipRepository,
            InternshipApplicationRepository applicationRepository,
            CompanyProfileRepository companyProfileRepository
    ) {
        this.userRepository = userRepository;
        this.internshipRepository = internshipRepository;
        this.applicationRepository = applicationRepository;
        this.companyProfileRepository = companyProfileRepository;
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse getOverview(int timeRangeDays) {
        int days = timeRangeDays <= 0 ? 30 : timeRangeDays;
        OffsetDateTime since = OffsetDateTime.now(ZoneOffset.UTC).minusDays(days);

        return new AdminOverviewResponse(
                days,

                userRepository.count(),
                userRepository.countByRole(Role.INTERN),
                userRepository.countByRole(Role.COMPANY),

                internshipRepository.count(),
                internshipRepository.countByStatus(InternshipStatus.OPEN),
                internshipRepository.countByStatus(InternshipStatus.CLOSED),

                applicationRepository.count(),
                applicationRepository.countByStatus(ApplicationStatus.ACCEPTED),
                applicationRepository.countByStatus(ApplicationStatus.REJECTED),
                applicationRepository.countByStatus(ApplicationStatus.APPLIED),

                userRepository.countByCreatedAtGreaterThanEqual(since),
                internshipRepository.countByCreatedAtGreaterThanEqual(since),
                applicationRepository.countByAppliedAtGreaterThanEqual(since),

                companyProfileRepository.countByApprovalStatus(ApprovalStatus.PENDING),
                internshipRepository.countByStatusAndApplicationDeadlineLessThan(
                        InternshipStatus.OPEN, LocalDate.now(ZoneOffset.UTC)),

                recentUsers(),
                recentInternships(),
                recentApplications()
        );
    }

    private List<AdminOverviewResponse.RecentUser> recentUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, RECENT_ITEMS_LIMIT))
                .map(u -> new AdminOverviewResponse.RecentUser(u.getId(), u.getEmail(), u.getRole().name(), u.getCreatedAt()))
                .getContent();
    }

    private List<AdminOverviewResponse.RecentInternship> recentInternships() {
        List<Internship> internships =
                internshipRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, RECENT_ITEMS_LIMIT)).getContent();

        Map<UUID, String> companyNamesById = companyNamesFor(
                internships.stream().map(Internship::getCompanyProfileId).distinct().toList());

        return internships.stream()
                .map(i -> new AdminOverviewResponse.RecentInternship(
                        i.getId(), i.getTitle(), companyNamesById.get(i.getCompanyProfileId()),
                        i.getStatus().name(), i.getCreatedAt()))
                .toList();
    }

    private List<AdminOverviewResponse.RecentApplication> recentApplications() {
        List<InternshipApplication> applications =
                applicationRepository.findAllByOrderByAppliedAtDesc(PageRequest.of(0, RECENT_ITEMS_LIMIT)).getContent();

        Map<UUID, Internship> internshipsById = internshipRepository
                .findAllById(applications.stream().map(InternshipApplication::getInternshipId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Internship::getId, i -> i));

        Map<UUID, String> companyNamesById = companyNamesFor(
                internshipsById.values().stream().map(Internship::getCompanyProfileId).distinct().toList());

        return applications.stream()
                .map(a -> {
                    Internship internship = internshipsById.get(a.getInternshipId());
                    String title = internship != null ? internship.getTitle() : null;
                    String companyName = internship != null ? companyNamesById.get(internship.getCompanyProfileId()) : null;
                    return new AdminOverviewResponse.RecentApplication(
                            a.getId(), title, companyName, a.getStatus().name(), a.getAppliedAt());
                })
                .toList();
    }

    private Map<UUID, String> companyNamesFor(List<UUID> companyProfileIds) {
        return companyProfileRepository.findAllById(companyProfileIds).stream()
                .collect(Collectors.toMap(CompanyProfile::getId, CompanyProfile::getCompanyName));
    }
}
