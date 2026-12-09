package com.internplatform.subscription.apple;

import jakarta.validation.constraints.NotBlank;

/**
 * The raw StoreKit 2 JWSTransaction string the mobile client gets back from `expo-iap` right
 * after a successful purchase/restore (`purchase.jwsRepresentationIOS` or equivalent) — never
 * anything the client has parsed or summarized itself. Verified independently server-side by
 * AppleJwsVerifier; nothing about this request is trusted until that verification succeeds.
 */
public record ApplePurchaseConfirmationRequest(

        @NotBlank(message = "signedTransactionInfo is required")
        String signedTransactionInfo

) {
}
