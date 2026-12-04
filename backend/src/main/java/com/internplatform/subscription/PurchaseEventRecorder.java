package com.internplatform.subscription;

import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * The idempotency gate every webhook processor (Apple, Google, sandbox) must call before
 * applying any state transition. Insert-first, not check-then-insert: the uniqueness of
 * provider_event_id is enforced by the database, not by a racy "does it already exist" read.
 */
@Component
public class PurchaseEventRecorder {

    private static final int MAX_PAYLOAD_LENGTH = 8000;

    private final SubscriptionPurchaseEventRepository repository;

    public PurchaseEventRecorder(SubscriptionPurchaseEventRepository repository) {
        this.repository = repository;
    }

    /** @return true if this provider_event_id had never been recorded before (the caller
     *  should proceed to apply its state transition); false if it's a redelivery (the caller
     *  must treat this as a safe no-op). */
    public boolean recordIfNew(
            SubscriptionPlatform platform,
            String notificationType,
            String providerEventId,
            String rawPayload,
            UUID subscriptionId,
            PurchaseEventOutcome outcome
    ) {
        int rowsInserted = repository.insertIfAbsent(
                UUID.randomUUID(),
                subscriptionId,
                platform.name(),
                notificationType,
                providerEventId,
                truncate(rawPayload),
                outcome.name(),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
        return rowsInserted > 0;
    }

    private String truncate(String payload) {
        if (payload == null) {
            return null;
        }
        return payload.length() > MAX_PAYLOAD_LENGTH ? payload.substring(0, MAX_PAYLOAD_LENGTH) : payload;
    }
}
