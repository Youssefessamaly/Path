package com.internplatform.companyprofile;

/**
 * Admin review status for a company account. See CompanyApprovalGuard for where this is
 * enforced and AdminCompanyRequestService for where an admin changes it.
 *
 * REJECTED and SUSPENDED both block every marketplace feature identically (see
 * CompanyApprovalGuard — any non-APPROVED status is rejected the same way), but they record
 * different admin decisions: REJECTED means the company never passed initial review; SUSPENDED
 * means it was APPROVED and later had that access revoked (see AdminCompanyController). Keeping
 * them distinct keeps the audit trail honest about which actually happened.
 */
public enum ApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED
}
