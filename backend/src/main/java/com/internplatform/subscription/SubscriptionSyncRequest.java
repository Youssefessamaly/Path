package com.internplatform.subscription;

import jakarta.validation.constraints.NotBlank;

/** originalTransactionId is supplied by the client (from StoreKit, after a purchase or restore)
 *  so sync can look a transaction up and attribute it to the caller even before any webhook
 *  has arrived — see SubscriptionSyncService. */
public record SubscriptionSyncRequest(@NotBlank String originalTransactionId) {
}
