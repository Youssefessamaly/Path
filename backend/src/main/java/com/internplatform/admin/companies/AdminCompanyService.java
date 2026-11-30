package com.internplatform.admin.companies;

import com.internplatform.admin.audit.AdminAuditLogger;
import com.internplatform.admin.audit.AdminAuditOutcome;
import com.internplatform.admin.internships.AdminInternshipListItemResponse;
import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Broader company oversight (full roster, detail, suspend/reactivate of an already-APPROVED
 * company) — deliberately separate from AdminCompanyRequestService, which owns only the
 * PENDING review queue's APPROVED/REJECTED decision. Neither service touches the other's
 * transitions: this one only ever moves APPROVED<->SUSPENDED (see setApprovalStatus).
 */
@Service
public class AdminCompanyService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String TARGET_TYPE = "COMPANY_PROFILE";

    private final CompanyProfileRepository companyProfileRepository;
    private final UserRepository userRepository;
    private final InternshipRepository internshipRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final AdminAuditLogger auditLogger;

    public AdminCompanyService(
            CompanyProfileRepository companyProfileRepository,
            UserRepository userRepository,
            InternshipRepository internshipRepository,
            InternshipApplicationRepository applicationRepository,
            AdminAuditLogger auditLogger
    ) {
        this.companyProfileRepository = companyProfileRepository;
        this.userRepository = userRepository;
        this.internshipRepository = internshipRepository;
        this.applicationRepository = applicationRepository;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public Page<AdminCompanyListItemResponse> listCompanies(
            ApprovalStatus approvalStatus, String nameSearch, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));

        Page<CompanyProfile> result = companyProfileRepository.search(approvalStatus, likePattern(nameSearch), pageable);

        return result.map(profile -> new AdminCompanyListItemResponse(
                profile.getId(),
                profile.getUserId(),
                profile.getCompanyName(),
                emailOf(profile.getUserId()),
                profile.getIndustry(),
                profile.getApprovalStatus().name(),
                profile.isOnboardingCompleted(),
                profile.getCreatedAt()
        ));
    }

    @Transactional(readOnly = true)
    public AdminCompanyDetailResponse getCompany(UUID companyProfileId) {
        CompanyProfile profile = findProfileOrThrow(companyProfileId);
        long internshipCount = internshipRepository.countByCompanyProfileId(companyProfileId);

        return new AdminCompanyDetailResponse(
                profile.getId(),
                profile.getUserId(),
                profile.getCompanyName(),
                emailOf(profile.getUserId()),
                profile.getIndustry(),
                profile.getCompanySize(),
                profile.getLocation(),
                profile.getWebsite(),
                profile.getDescription(),
                profile.getContactName(),
                profile.getContactPhone(),
                profile.getApprovalStatus().name(),
                profile.isOnboardingCompleted(),
                profile.getOnboardingCompletedAt(),
                profile.getApprovalReviewedAt(),
                internshipCount,
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminInternshipListItemResponse> getCompanyInternships(UUID companyProfileId, int page, int size) {
        CompanyProfile profile = findProfileOrThrow(companyProfileId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));

        Page<Internship> internships = internshipRepository.search(companyProfileId, null, null, pageable);

        return internships.map(i -> new AdminInternshipListItemResponse(
                i.getId(),
                i.getCompanyProfileId(),
                profile.getCompanyName(),
                i.getTitle(),
                i.getStatus().name(),
                i.getApplicationDeadline(),
                applicationRepository.countByInternshipId(i.getId()),
                i.getCreatedAt()
        ));
    }

    /**
     * Only ever a transition between APPROVED and SUSPENDED. A company still PENDING or
     * REJECTED must go through the initial-review workflow first (AdminCompanyRequestService)
     * — this endpoint refuses with 409 rather than letting an admin accidentally "approve" a
     * company by suspending-then-reactivating it, which would skip that review entirely.
     */
    @Transactional
    public AdminCompanyDetailResponse setApprovalStatus(UUID companyProfileId, ApprovalStatus newStatus, UUID actingAdminId) {
        if (newStatus != ApprovalStatus.APPROVED && newStatus != ApprovalStatus.SUSPENDED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status must be APPROVED or SUSPENDED");
        }

        CompanyProfile profile = findProfileOrThrow(companyProfileId);
        ApprovalStatus current = profile.getApprovalStatus();

        boolean validTransition = (current == ApprovalStatus.APPROVED && newStatus == ApprovalStatus.SUSPENDED)
                || (current == ApprovalStatus.SUSPENDED && newStatus == ApprovalStatus.APPROVED);

        if (!validTransition) {
            auditLogger.record(actingAdminId, action(newStatus), TARGET_TYPE, companyProfileId, AdminAuditOutcome.FAILURE,
                    Map.of("currentStatus", current.name(), "requestedStatus", newStatus.name()));
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only an APPROVED company can be suspended, and only a SUSPENDED company can be reactivated here");
        }

        profile.recordApprovalDecision(newStatus, OffsetDateTime.now(ZoneOffset.UTC));
        CompanyProfile saved = companyProfileRepository.saveAndFlush(profile);

        auditLogger.record(actingAdminId, action(newStatus), TARGET_TYPE, companyProfileId, AdminAuditOutcome.SUCCESS,
                Map.of("companyName", String.valueOf(saved.getCompanyName()), "previousStatus", current.name()));

        return getCompany(saved.getId());
    }

    private String action(ApprovalStatus newStatus) {
        return newStatus == ApprovalStatus.SUSPENDED ? "COMPANY_SUSPENDED" : "COMPANY_REACTIVATED";
    }

    private CompanyProfile findProfileOrThrow(UUID companyProfileId) {
        return companyProfileRepository.findById(companyProfileId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
    }

    private String emailOf(UUID userId) {
        return userRepository.findById(userId).map(User::getEmail).orElse(null);
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    /** Null when there's nothing to search for — see UserRepository.search for why this is
     *  built here rather than with concat()/lower() in JPQL. */
    private String likePattern(String rawSearch) {
        if (rawSearch == null || rawSearch.isBlank()) {
            return null;
        }
        return "%" + rawSearch.trim().toLowerCase(Locale.ROOT) + "%";
    }
}
