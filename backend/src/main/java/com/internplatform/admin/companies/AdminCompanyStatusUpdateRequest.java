package com.internplatform.admin.companies;

import com.internplatform.companyprofile.ApprovalStatus;
import jakarta.validation.constraints.NotNull;

/** Only ever APPROVED (reactivate) or SUSPENDED (suspend) — see AdminCompanyService, which
 *  rejects anything else and also rejects attempting this on a company that is still
 *  PENDING/REJECTED (those belong to the initial-review workflow, AdminCompanyRequestService,
 *  not this one). */
public record AdminCompanyStatusUpdateRequest(
        @NotNull(message = "status is required")
        ApprovalStatus status
) {
}
