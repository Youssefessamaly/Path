package com.internplatform.admin.audit;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/**
 * The single write path for admin_audit_log — every admin service that performs a sensitive
 * action calls this rather than saving an AdminAuditLog directly, so the "never put a password,
 * token, storage credential, or full CV/body text in metadata" rule has exactly one place to
 * hold, and so every call site gets the same length-capping behavior for free.
 *
 * Deliberately NOT wrapped in try/catch: this is called from within the same @Transactional
 * business method it's auditing (see AdminUserService, AdminCompanyController, etc.), so a
 * failure to record the audit entry rolls back the action it would have described rather than
 * silently leaving an unaudited mutation in place.
 */
@Component
public class AdminAuditLogger {

    private static final int MAX_METADATA_JSON_LENGTH = 2000;

    private final AdminAuditLogRepository repository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AdminAuditLogger(AdminAuditLogRepository repository) {
        this.repository = repository;
    }

    public void record(UUID adminUserId, String action, String targetType, UUID targetId, AdminAuditOutcome outcome) {
        record(adminUserId, action, targetType, targetId, outcome, null);
    }

    public void record(
            UUID adminUserId,
            String action,
            String targetType,
            UUID targetId,
            AdminAuditOutcome outcome,
            Map<String, ?> metadata
    ) {
        String metadataJson = toJson(metadata);
        repository.save(new AdminAuditLog(adminUserId, action, targetType, targetId, outcome, metadataJson));
    }

    private String toJson(Map<String, ?> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return null;
        }
        String json = objectMapper.writeValueAsString(metadata);
        // A truncated-but-non-empty record is still more useful than refusing to audit at all —
        // this only ever affects unusually verbose metadata, never the core who/what/when/outcome.
        return json.length() > MAX_METADATA_JSON_LENGTH
                ? json.substring(0, MAX_METADATA_JSON_LENGTH)
                : json;
    }
}
