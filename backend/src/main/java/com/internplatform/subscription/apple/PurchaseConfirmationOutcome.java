package com.internplatform.subscription.apple;

/**
 * The result of confirming one client-submitted StoreKit 2 signed transaction (see
 * ApplePurchaseConfirmationService). A JWS that fails verification outright (malformed,
 * untrusted chain) never reaches this enum at all — the controller rejects it with 400, the
 * same way AppleNotificationController already treats AppleJwsVerificationException. This enum
 * covers only a transaction that verified successfully but whose business outcome the client
 * still needs to branch on.
 */
public enum PurchaseConfirmationOutcome {
    /** The transaction verified and is unambiguously the calling user's own. This does NOT by
     *  itself mean access is currently active — check the accompanying EntitlementContext's
     *  own `active` field for that (e.g. a client replaying its own already-revoked
     *  transaction gets ENTITLED here with entitlement.active=false, never
     *  OWNERSHIP_CONFLICT, because attribution was never in question). */
    ENTITLED,
    /** The signed transaction's own appAccountToken does not match the authenticated caller,
     *  OR its originalTransactionId already belongs to a different PATH user. Never
     *  reassigned automatically — this always needs a human (support) to resolve. */
    OWNERSHIP_CONFLICT
}
