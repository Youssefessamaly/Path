package com.internplatform.subscription.apple;

import com.internplatform.subscription.EntitlementContext;

/**
 * entitlement is populated only for ENTITLED — for OWNERSHIP_CONFLICT/INVALID it stays null
 * rather than leaking another account's entitlement state. message is a short, non-sensitive,
 * client-displayable explanation (never a raw exception message or stack trace).
 */
public record ApplePurchaseConfirmationResponse(
        PurchaseConfirmationOutcome outcome,
        EntitlementContext entitlement,
        String message
) {

    static ApplePurchaseConfirmationResponse entitled(EntitlementContext entitlement) {
        return new ApplePurchaseConfirmationResponse(PurchaseConfirmationOutcome.ENTITLED, entitlement, null);
    }

    static ApplePurchaseConfirmationResponse ownershipConflict(String message) {
        return new ApplePurchaseConfirmationResponse(PurchaseConfirmationOutcome.OWNERSHIP_CONFLICT, null, message);
    }
}
