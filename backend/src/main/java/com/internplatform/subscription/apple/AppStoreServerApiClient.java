package com.internplatform.subscription.apple;

import java.util.Optional;

/**
 * Looks up a transaction's current status directly from Apple's App Store Server API —
 * independent of (and useful when a client restores a purchase ahead of) any webhook delivery.
 * No implementation backed by real Apple App Store Connect credentials exists yet (see
 * NoopAppStoreServerApiClient); adding one is a separate, credential-gated increment.
 */
public interface AppStoreServerApiClient {

    Optional<AppleTransactionStatus> fetchLatestTransactionStatus(String originalTransactionId);
}
