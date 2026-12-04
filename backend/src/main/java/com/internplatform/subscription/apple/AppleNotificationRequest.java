package com.internplatform.subscription.apple;

/** The entire body Apple POSTs for every App Store Server Notification V2 call — a single
 *  signed JWS string, nothing else at the top level. */
public record AppleNotificationRequest(String signedPayload) {
}
