package com.internplatform.admin.users;

import jakarta.validation.constraints.NotNull;

/** The only two outcomes an admin may set: active (true) or suspended (false). */
public record AdminUserStatusUpdateRequest(
        @NotNull(message = "enabled is required")
        Boolean enabled
) {
}
