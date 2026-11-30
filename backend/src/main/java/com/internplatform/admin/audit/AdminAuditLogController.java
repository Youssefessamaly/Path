package com.internplatform.admin.audit;

import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * ADMIN-only audit log viewer. Access is enforced entirely by SecurityConfig
 * (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")), matching every other admin
 * controller's convention — see AdminCompanyRequestController.
 */
@RestController
@RequestMapping("/api/v1/admin/audit-log")
public class AdminAuditLogController {

    private static final int DEFAULT_PAGE_SIZE = 25;
    private static final int MAX_PAGE_SIZE = 100;

    private final AdminAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public AdminAuditLogController(AdminAuditLogRepository auditLogRepository, UserRepository userRepository) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    public Page<AdminAuditLogResponse> list(
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));

        Page<AdminAuditLog> result = (targetType != null && targetId != null)
                ? auditLogRepository.findAllByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId, pageable)
                : auditLogRepository.findAllByOrderByCreatedAtDesc(pageable);

        // One batched lookup for the whole page rather than one query per row — the admin
        // table is tiny, but there is no reason to pay an N+1 cost here regardless.
        Map<UUID, String> emailsByAdminId = userRepository
                .findAllById(result.getContent().stream().map(AdminAuditLog::getAdminUserId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(User::getId, User::getEmail));

        return result.map(log -> toResponse(log, emailsByAdminId.get(log.getAdminUserId())));
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    private AdminAuditLogResponse toResponse(AdminAuditLog log, String adminEmail) {
        return new AdminAuditLogResponse(
                log.getId(),
                log.getAdminUserId(),
                adminEmail,
                log.getAction(),
                log.getTargetType(),
                log.getTargetId(),
                log.getOutcome(),
                log.getMetadataJson(),
                log.getCreatedAt()
        );
    }
}
