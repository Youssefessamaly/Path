package com.internplatform.subscription;

/**
 * ACTIVE/GRACE both grant PATH Plus access (see EntitlementService.isPlusActive) — GRACE exists
 * only so the UI can tell a student "your payment needs attention" instead of silently treating
 * a billing-retry window the same as a fully active subscription. EXPIRED and REVOKED both deny
 * access; REVOKED is kept distinct from EXPIRED so support/admin tooling can tell a refund or
 * chargeback apart from a subscription simply lapsing.
 */
public enum SubscriptionStatus {
    ACTIVE,
    GRACE,
    EXPIRED,
    REVOKED
}
