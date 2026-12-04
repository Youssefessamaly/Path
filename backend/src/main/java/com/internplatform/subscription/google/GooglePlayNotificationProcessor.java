package com.internplatform.subscription.google;

import com.internplatform.subscription.PurchaseEventOutcome;
import com.internplatform.subscription.PurchaseEventRecorder;
import com.internplatform.subscription.SubscriptionPlatform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Base64;

/**
 * Deliberately a stub, unlike AppleNotificationProcessor: records every Pub/Sub push delivery
 * for audit/debugging via PurchaseEventRecorder, but never touches user_subscriptions. Two
 * reasons this is scoped down for now (see the PATH Plus implementation plan, Phase 1):
 *
 * 1. This endpoint does NOT verify the request actually came from Google — Pub/Sub push
 *    authentication requires validating a Google-signed OIDC bearer token on the request,
 *    which is real work this increment doesn't include yet. Because of that, applying a state
 *    transition based on unverified input would let anyone who finds this URL grant/revoke
 *    arbitrary PATH Plus access — recording-only means the worst an attacker can do today is
 *    pollute the audit log, never actually change entitlement.
 * 2. Real Android billing isn't being tested yet (see app.subscription constraints); Apple's
 *    sandbox is this phase's actual test surface.
 */
@Service
public class GooglePlayNotificationProcessor {

    private static final Logger log = LoggerFactory.getLogger(GooglePlayNotificationProcessor.class);

    private final PurchaseEventRecorder purchaseEventRecorder;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public GooglePlayNotificationProcessor(PurchaseEventRecorder purchaseEventRecorder) {
        this.purchaseEventRecorder = purchaseEventRecorder;
    }

    public void process(String rawPubSubEnvelope) {
        JsonNode envelope = objectMapper.readTree(rawPubSubEnvelope);
        JsonNode message = envelope.path("message");
        String messageId = message.path("messageId").asText(null);
        String data = message.path("data").asText(null);

        if (messageId == null) {
            log.warn("Google Play Pub/Sub push had no message.messageId; cannot deduplicate, dropping");
            return;
        }

        String decodedNotification = decodeData(data);
        boolean isNew = purchaseEventRecorder.recordIfNew(SubscriptionPlatform.GOOGLE_PLAY, "RTDN",
                messageId, decodedNotification != null ? decodedNotification : rawPubSubEnvelope, null,
                PurchaseEventOutcome.PROCESSED);

        if (!isNew) {
            log.info("Ignoring redelivered Google Play Pub/Sub message {}", messageId);
            return;
        }

        log.info("Recorded Google Play RTDN message {} (no state transition applied — see class Javadoc)", messageId);
    }

    private String decodeData(String base64Data) {
        if (base64Data == null) {
            return null;
        }
        try {
            return new String(Base64.getDecoder().decode(base64Data));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
