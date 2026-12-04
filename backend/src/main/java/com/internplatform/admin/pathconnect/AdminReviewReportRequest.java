package com.internplatform.admin.pathconnect;

import com.internplatform.pathconnect.ReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** revokeRepresentative is boxed, not primitive — omitting it from the request body must
 *  default to "don't revoke", not fail deserialization outright (a bare JSON object with no
 *  matching value for a primitive record component is rejected rather than defaulted). */
public record AdminReviewReportRequest(
        @NotNull ReportStatus status,
        @Size(max = 2000) String resolutionNote,
        Boolean revokeRepresentative
) {

    public boolean shouldRevokeRepresentative() {
        return Boolean.TRUE.equals(revokeRepresentative);
    }
}
