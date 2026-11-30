package com.internplatform.admin.moderation;

import com.internplatform.admin.audit.AdminAuditLogger;
import com.internplatform.admin.audit.AdminAuditOutcome;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internship.InternshipRepository;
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
 * Minimal admin-initiated moderation. PATH has no user-facing "report a company/internship/
 * user" feature anywhere today (verified against both the mobile app and company-web) — this
 * is deliberately scoped as an ADMIN raising and resolving a flag on something they noticed,
 * never presented as if it came from an end-user report that doesn't exist.
 */
@Service
public class AdminModerationService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String AUDIT_TARGET_TYPE = "MODERATION_FLAG";

    private final ModerationFlagRepository moderationFlagRepository;
    private final UserRepository userRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final InternshipRepository internshipRepository;
    private final AdminAuditLogger auditLogger;

    public AdminModerationService(
            ModerationFlagRepository moderationFlagRepository,
            UserRepository userRepository,
            CompanyProfileRepository companyProfileRepository,
            InternshipRepository internshipRepository,
            AdminAuditLogger auditLogger
    ) {
        this.moderationFlagRepository = moderationFlagRepository;
        this.userRepository = userRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.internshipRepository = internshipRepository;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public Page<ModerationFlagResponse> listFlags(ModerationFlagStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return moderationFlagRepository.search(status, pageable).map(this::toResponse);
    }

    @Transactional
    public ModerationFlagResponse createFlag(ModerationFlagCreateRequest request, UUID actingAdminId) {
        if (!targetExists(request.targetType(), request.targetId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    request.targetType() + " " + request.targetId() + " does not exist");
        }

        ModerationFlag flag = new ModerationFlag(request.targetType(), request.targetId(), actingAdminId, request.note());
        ModerationFlag saved = moderationFlagRepository.saveAndFlush(flag);

        auditLogger.record(actingAdminId, "MODERATION_FLAG_RAISED", AUDIT_TARGET_TYPE, saved.getId(),
                AdminAuditOutcome.SUCCESS,
                Map.of("targetType", request.targetType().name(), "targetId", request.targetId().toString()));

        return toResponse(saved);
    }

    @Transactional
    public ModerationFlagResponse resolveFlag(UUID flagId, ModerationFlagResolveRequest request, UUID actingAdminId) {
        ModerationFlag flag = moderationFlagRepository.findById(flagId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Moderation flag not found"));

        if (flag.getStatus() == ModerationFlagStatus.RESOLVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This flag has already been resolved");
        }

        flag.resolve(actingAdminId, request.resolutionNote(), OffsetDateTime.now(ZoneOffset.UTC));
        ModerationFlag saved = moderationFlagRepository.saveAndFlush(flag);

        auditLogger.record(actingAdminId, "MODERATION_FLAG_RESOLVED", AUDIT_TARGET_TYPE, flagId, AdminAuditOutcome.SUCCESS);

        return toResponse(saved);
    }

    private boolean targetExists(ModerationTargetType targetType, UUID targetId) {
        return switch (targetType) {
            case USER -> userRepository.existsById(targetId);
            case COMPANY_PROFILE -> companyProfileRepository.existsById(targetId);
            case INTERNSHIP -> internshipRepository.existsById(targetId);
        };
    }

    private String targetLabel(ModerationTargetType targetType, UUID targetId) {
        return switch (targetType) {
            case USER -> userRepository.findById(targetId).map(User::getEmail).orElse(null);
            case COMPANY_PROFILE -> companyProfileRepository.findById(targetId)
                    .map(p -> p.getCompanyName()).orElse(null);
            case INTERNSHIP -> internshipRepository.findById(targetId)
                    .map(i -> i.getTitle()).orElse(null);
        };
    }

    private String emailOf(UUID userId) {
        return userId == null ? null : userRepository.findById(userId).map(User::getEmail).orElse(null);
    }

    private ModerationFlagResponse toResponse(ModerationFlag flag) {
        return new ModerationFlagResponse(
                flag.getId(),
                flag.getTargetType(),
                flag.getTargetId(),
                targetLabel(flag.getTargetType(), flag.getTargetId()),
                flag.getRaisedByAdminId(),
                emailOf(flag.getRaisedByAdminId()),
                flag.getNote(),
                flag.getStatus(),
                flag.getResolvedByAdminId(),
                emailOf(flag.getResolvedByAdminId()),
                flag.getResolvedAt(),
                flag.getResolutionNote(),
                flag.getCreatedAt(),
                flag.getUpdatedAt()
        );
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
