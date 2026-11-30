package com.internplatform.admin.internships;

import com.internplatform.admin.audit.AdminAuditLogger;
import com.internplatform.admin.audit.AdminAuditOutcome;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internship.InternshipSkillResponse;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internprofile.Skill;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Admin-wide internship oversight: browse every listing on the platform, inspect full detail,
 * and close a listing administratively. Deliberately does not expose a way to re-open a closed
 * internship — nothing in the existing company-facing workflow supports that either (see
 * InternshipService.closeInternship), so this never introduces a transition the rest of the
 * platform doesn't already have.
 */
@Service
public class AdminInternshipService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String TARGET_TYPE = "INTERNSHIP";

    private final InternshipRepository internshipRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final AdminAuditLogger auditLogger;

    public AdminInternshipService(
            InternshipRepository internshipRepository,
            CompanyProfileRepository companyProfileRepository,
            InternshipApplicationRepository applicationRepository,
            AdminAuditLogger auditLogger
    ) {
        this.internshipRepository = internshipRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.applicationRepository = applicationRepository;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public Page<AdminInternshipListItemResponse> listInternships(
            UUID companyProfileId, InternshipStatus status, String titleSearch, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));

        Page<Internship> internships =
                internshipRepository.search(companyProfileId, status, likePattern(titleSearch), pageable);

        Map<UUID, String> companyNamesById = companyNamesFor(internships.getContent());

        return internships.map(i -> new AdminInternshipListItemResponse(
                i.getId(),
                i.getCompanyProfileId(),
                companyNamesById.get(i.getCompanyProfileId()),
                i.getTitle(),
                i.getStatus().name(),
                i.getApplicationDeadline(),
                applicationRepository.countByInternshipId(i.getId()),
                i.getCreatedAt()
        ));
    }

    @Transactional(readOnly = true)
    public AdminInternshipDetailResponse getInternship(UUID internshipId) {
        Internship internship = findOrThrow(internshipId);
        return toDetail(internship);
    }

    /** Idempotent, matching InternshipService.closeInternship's own behavior: closing an
     *  already-CLOSED internship is a silent no-op rather than an error. */
    @Transactional
    public AdminInternshipDetailResponse closeInternship(UUID internshipId, UUID actingAdminId) {
        Internship internship = findOrThrow(internshipId);

        if (internship.getStatus() != InternshipStatus.CLOSED) {
            internship.setStatus(InternshipStatus.CLOSED);
            internship = internshipRepository.saveAndFlush(internship);

            auditLogger.record(actingAdminId, "INTERNSHIP_CLOSED", TARGET_TYPE, internshipId, AdminAuditOutcome.SUCCESS,
                    Map.of("title", String.valueOf(internship.getTitle())));
        }

        return toDetail(internship);
    }

    private AdminInternshipDetailResponse toDetail(Internship internship) {
        CompanyProfile profile = companyProfileRepository.findById(internship.getCompanyProfileId()).orElse(null);

        List<InternshipSkillResponse> skills = internship.getSkills().stream()
                .sorted(Comparator.comparing(Skill::getName))
                .map(skill -> new InternshipSkillResponse(skill.getId(), skill.getName()))
                .toList();

        List<String> targetMajors = internship.getTargetMajors().stream()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();

        boolean pastDeadlineStillOpen = internship.getStatus() == InternshipStatus.OPEN
                && internship.getApplicationDeadline().isBefore(LocalDate.now(ZoneOffset.UTC));

        return new AdminInternshipDetailResponse(
                internship.getId(),
                internship.getCompanyProfileId(),
                profile != null ? profile.getCompanyName() : null,
                profile != null ? profile.getApprovalStatus().name() : null,
                internship.getTitle(),
                internship.getDescription(),
                internship.getLocation(),
                internship.getWorkMode().name(),
                internship.getApplicationDeadline(),
                internship.getStartDate(),
                internship.getDurationMonths(),
                internship.getStatus().name(),
                internship.getApplicationMethod().name(),
                internship.getExternalApplicationUrl(),
                skills,
                targetMajors,
                internship.getMinimumAcademicYear(),
                applicationRepository.countByInternshipId(internship.getId()),
                pastDeadlineStillOpen,
                internship.getCreatedAt(),
                internship.getUpdatedAt()
        );
    }

    private Map<UUID, String> companyNamesFor(List<Internship> internships) {
        var ids = internships.stream().map(Internship::getCompanyProfileId).distinct().toList();
        return companyProfileRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(CompanyProfile::getId, CompanyProfile::getCompanyName));
    }

    private Internship findOrThrow(UUID internshipId) {
        return internshipRepository.findById(internshipId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Internship not found"));
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    private String likePattern(String rawSearch) {
        if (rawSearch == null || rawSearch.isBlank()) {
            return null;
        }
        return "%" + rawSearch.trim().toLowerCase(Locale.ROOT) + "%";
    }
}
