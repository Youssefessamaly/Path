package com.internplatform.subscription.apple;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public endpoint called directly by Apple's servers — see SecurityConfig's permitAll carve-out
 * for /api/v1/webhooks/apple/**. Authenticity is enforced inside AppleJwsVerifier (the x5c
 * chain-of-trust check), not by this layer; CORS/CSRF are irrelevant to a server-to-server call.
 *
 * Always returns 200 for a well-formed, successfully-processed-or-safely-ignored notification —
 * Apple retries on any non-2xx response, and a redelivered notification is already a safe no-op
 * via PurchaseEventRecorder. Only a verification failure (malformed/untrusted JWS) returns 400,
 * which Apple will also retry; a 400 here most likely means our trusted-root material or
 * verification logic itself needs attention, not a transient issue worth silently swallowing.
 */
@RestController
public class AppleNotificationController {

    private static final Logger log = LoggerFactory.getLogger(AppleNotificationController.class);

    private final AppleNotificationProcessor processor;

    public AppleNotificationController(AppleNotificationProcessor processor) {
        this.processor = processor;
    }

    @PostMapping("/api/v1/webhooks/apple/app-store-notifications")
    public ResponseEntity<Void> receiveNotification(@RequestBody AppleNotificationRequest request) {
        try {
            processor.process(request.signedPayload());
            return ResponseEntity.ok().build();
        } catch (AppleJwsVerificationException error) {
            log.warn("Rejected Apple notification: {}", error.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }
}
