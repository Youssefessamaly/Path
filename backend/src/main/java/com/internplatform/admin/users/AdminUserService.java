package com.internplatform.admin.users;

import com.internplatform.admin.audit.AdminAuditLogger;
import com.internplatform.admin.audit.AdminAuditOutcome;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminUserService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String TARGET_TYPE = "USER";

    private final UserRepository userRepository;
    private final InternProfileRepository internProfileRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final AdminAuditLogger auditLogger;

    public AdminUserService(
            UserRepository userRepository,
            InternProfileRepository internProfileRepository,
            CompanyProfileRepository companyProfileRepository,
            AdminAuditLogger auditLogger
    ) {
        this.userRepository = userRepository;
        this.internProfileRepository = internProfileRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserListItemResponse> listUsers(Role role, Boolean enabled, String emailSearch, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        String emailPattern = likePattern(emailSearch);

        return userRepository.search(role, enabled, emailPattern, pageable)
                .map(u -> new AdminUserListItemResponse(u.getId(), u.getEmail(), u.getRole().name(), u.isEnabled(), u.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUser(UUID userId) {
        return toDetail(findUserOrThrow(userId));
    }

    /**
     * Suspends (enabled=false) or reactivates (enabled=true) an INTERN or COMPANY account.
     * Never permitted against an ADMIN account — this also transitively blocks an admin from
     * ever suspending themselves, since the acting admin's own account is always role ADMIN.
     * Takes effect immediately: JwtAuthenticationConverter rejects a disabled user's existing
     * token on its very next request (see SecurityConfig), so there is no separate "revoke
     * session" step to implement.
     */
    @Transactional
    public AdminUserDetailResponse setEnabled(UUID userId, boolean enabled, UUID actingAdminId) {
        User user = findUserOrThrow(userId);

        if (user.getRole() == Role.ADMIN) {
            auditLogger.record(actingAdminId, action(enabled), TARGET_TYPE, userId, AdminAuditOutcome.FAILURE,
                    Map.of("reason", "target is an ADMIN account"));
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin accounts cannot be suspended or reactivated here");
        }

        user.setEnabled(enabled);
        User saved = userRepository.saveAndFlush(user);

        auditLogger.record(actingAdminId, action(enabled), TARGET_TYPE, userId, AdminAuditOutcome.SUCCESS,
                Map.of("targetEmail", saved.getEmail(), "targetRole", saved.getRole().name()));

        return toDetail(saved);
    }

    private String action(boolean enabled) {
        return enabled ? "USER_REACTIVATED" : "USER_SUSPENDED";
    }

    private User findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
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

    private AdminUserDetailResponse toDetail(User user) {
        AdminUserDetailResponse.LinkedInternProfile internProfile = user.getRole() == Role.INTERN
                ? internProfileRepository.findByUserId(user.getId()).map(this::toLinkedIntern).orElse(null)
                : null;

        AdminUserDetailResponse.LinkedCompanyProfile companyProfile = user.getRole() == Role.COMPANY
                ? companyProfileRepository.findByUserId(user.getId()).map(this::toLinkedCompany).orElse(null)
                : null;

        return new AdminUserDetailResponse(
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                internProfile,
                companyProfile
        );
    }

    private AdminUserDetailResponse.LinkedInternProfile toLinkedIntern(InternProfile profile) {
        return new AdminUserDetailResponse.LinkedInternProfile(
                profile.getId(),
                profile.getFirstName(),
                profile.getLastName(),
                profile.getPhoneNumber(),
                profile.getInstitutionName(),
                profile.getAcademicLevel() != null ? profile.getAcademicLevel().name() : null,
                profile.getMajor()
        );
    }

    private AdminUserDetailResponse.LinkedCompanyProfile toLinkedCompany(CompanyProfile profile) {
        return new AdminUserDetailResponse.LinkedCompanyProfile(
                profile.getId(),
                profile.getCompanyName(),
                profile.getIndustry(),
                profile.getApprovalStatus().name(),
                profile.isOnboardingCompleted()
        );
    }
}
