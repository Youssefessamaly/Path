package com.internplatform.admin.users;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminUserListItemResponse(
        UUID id,
        String email,
        String role,
        boolean enabled,
        OffsetDateTime createdAt
) {
}
