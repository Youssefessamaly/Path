package com.internplatform.subscription.apple;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * The only AppStoreServerApiClient bean today: no real App Store Connect API key exists yet, so
 * a sync request simply gets no new information back (never a fabricated or guessed status).
 * When a real implementation is added, both it and this class should switch to
 * @ConditionalOnProperty (the pattern com.internplatform.screening.ai already uses for its
 * disabled-vs-anthropic beans) — @ConditionalOnMissingBean is not reliable on a plain
 * @Component/@Service picked up by classpath scanning, only on @Bean methods in a
 * @Configuration class.
 */
@Service
public class NoopAppStoreServerApiClient implements AppStoreServerApiClient {

    private static final Logger log = LoggerFactory.getLogger(NoopAppStoreServerApiClient.class);

    @Override
    public Optional<AppleTransactionStatus> fetchLatestTransactionStatus(String originalTransactionId) {
        log.info("App Store Server API is not configured; sync for transaction {} returns no new information",
                originalTransactionId);
        return Optional.empty();
    }
}
