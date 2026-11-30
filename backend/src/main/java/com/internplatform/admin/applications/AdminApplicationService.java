package com.internplatform.admin.applications;

import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internshipapplication.ApplicationStatus;
import com.internplatform.internshipapplication.InternshipApplication;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Read-only admin visibility into applications across the whole platform. Deliberately has no
 * write path at all: the platform's existing company-driven application status workflow
 * (InternshipApplicationService/CompanyApplicationService) is the only place a status ever
 * changes. An admin override, if ever genuinely needed, belongs in its own separate, audited,
 * permission-controlled workflow — not bolted onto this read surface.
 */
@Service
public class AdminApplicationService {

    private static final int MAX_PAGE_SIZE = 100;

    private final InternshipApplicationRepository applicationRepository;
    private final InternshipRepository internshipRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final InternProfileRepository internProfileRepository;
    private final UserRepository userRepository;

    public AdminApplicationService(
            InternshipApplicationRepository applicationRepository,
            InternshipRepository internshipRepository,
            CompanyProfileRepository companyProfileRepository,
            InternProfileRepository internProfileRepository,
            UserRepository userRepository
    ) {
        this.applicationRepository = applicationRepository;
        this.internshipRepository = internshipRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.internProfileRepository = internProfileRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminApplicationListItemResponse> listApplications(
            UUID internshipId, UUID internProfileId, ApplicationStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<InternshipApplication> applications =
                applicationRepository.search(internshipId, internProfileId, status, pageable);

        List<InternshipApplication> content = applications.getContent();
        Map<UUID, Internship> internshipsById = internshipsFor(content);
        Map<UUID, String> companyNamesById = companyNamesFor(internshipsById.values());
        Map<UUID, InternProfile> internProfilesById = internProfilesFor(content);
        Map<UUID, String> applicantEmailsById = applicantEmailsFor(internProfilesById.values());

        return applications.map(a -> {
            Internship internship = internshipsById.get(a.getInternshipId());
            InternProfile internProfile = internProfilesById.get(a.getInternProfileId());
            return new AdminApplicationListItemResponse(
                    a.getId(),
                    a.getInternshipId(),
                    internship != null ? internship.getTitle() : null,
                    internship != null ? internship.getCompanyProfileId() : null,
                    internship != null ? companyNamesById.get(internship.getCompanyProfileId()) : null,
                    a.getInternProfileId(),
                    applicantNameOf(internProfile),
                    internProfile != null ? applicantEmailsById.get(internProfile.getUserId()) : null,
                    a.getStatus().name(),
                    a.getAppliedAt()
            );
        });
    }

    @Transactional(readOnly = true)
    public AdminApplicationDetailResponse getApplication(UUID applicationId) {
        InternshipApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));

        Internship internship = internshipRepository.findById(application.getInternshipId()).orElse(null);
        CompanyProfile company = internship != null
                ? companyProfileRepository.findById(internship.getCompanyProfileId()).orElse(null)
                : null;
        InternProfile internProfile = internProfileRepository.findById(application.getInternProfileId()).orElse(null);
        String applicantEmail = internProfile != null
                ? userRepository.findById(internProfile.getUserId()).map(User::getEmail).orElse(null)
                : null;

        return new AdminApplicationDetailResponse(
                application.getId(),
                application.getInternshipId(),
                internship != null ? internship.getTitle() : null,
                internship != null ? internship.getCompanyProfileId() : null,
                company != null ? company.getCompanyName() : null,
                application.getInternProfileId(),
                applicantNameOf(internProfile),
                applicantEmail,
                application.getStatus().name(),
                application.getCoverLetter(),
                application.getInterestReason(),
                application.getLinkedinUrl(),
                application.getPortfolioUrl(),
                application.getCvFileName(),
                application.getCvUploadedAt(),
                application.isAiAnalysisConsent(),
                application.getAppliedAt(),
                application.getUpdatedAt()
        );
    }

    private String applicantNameOf(InternProfile profile) {
        if (profile == null) {
            return null;
        }
        String full = String.join(" ",
                profile.getFirstName() != null ? profile.getFirstName() : "",
                profile.getLastName() != null ? profile.getLastName() : "").trim();
        return full.isEmpty() ? null : full;
    }

    private Map<UUID, Internship> internshipsFor(List<InternshipApplication> applications) {
        var ids = applications.stream().map(InternshipApplication::getInternshipId).distinct().toList();
        return internshipRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Internship::getId, i -> i));
    }

    private Map<UUID, String> companyNamesFor(java.util.Collection<Internship> internships) {
        var ids = internships.stream().map(Internship::getCompanyProfileId).distinct().toList();
        return companyProfileRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(CompanyProfile::getId, CompanyProfile::getCompanyName));
    }

    private Map<UUID, InternProfile> internProfilesFor(List<InternshipApplication> applications) {
        var ids = applications.stream().map(InternshipApplication::getInternProfileId).distinct().toList();
        return internProfileRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(InternProfile::getId, p -> p));
    }

    private Map<UUID, String> applicantEmailsFor(java.util.Collection<InternProfile> profiles) {
        var userIds = profiles.stream().map(InternProfile::getUserId).distinct().toList();
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getEmail));
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
