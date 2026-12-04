package com.internplatform.subscription.google;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public endpoint for Google Play's Real-time Developer Notifications (Pub/Sub push). See
 * GooglePlayNotificationProcessor's Javadoc for why this is intentionally record-only — no
 * authenticity verification yet, so no state transition is ever applied from here.
 */
@RestController
public class GooglePlayNotificationController {

    private final GooglePlayNotificationProcessor processor;

    public GooglePlayNotificationController(GooglePlayNotificationProcessor processor) {
        this.processor = processor;
    }

    @PostMapping("/api/v1/webhooks/google/play-rtdn")
    public ResponseEntity<Void> receiveNotification(@RequestBody String rawPubSubEnvelope) {
        processor.process(rawPubSubEnvelope);
        return ResponseEntity.ok().build();
    }
}
