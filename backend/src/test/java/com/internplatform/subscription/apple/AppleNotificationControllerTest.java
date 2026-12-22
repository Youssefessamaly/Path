package com.internplatform.subscription.apple;

import com.internplatform.subscription.SubscriptionPlatform;
import com.internplatform.subscription.SubscriptionPurchaseEventRepository;
import com.internplatform.subscription.SubscriptionStatus;
import com.internplatform.subscription.UserSubscription;
import com.internplatform.subscription.UserSubscriptionRepository;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.util.Base64;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.security.KeyFactory;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end through the real public endpoint, using the same self-generated PATH-Test
 * certificate chain as AppleJwsVerifierTest (see that class's Javadoc for why). Covers: a
 * SUBSCRIBED notification creating an ACTIVE subscription attributed via appAccountToken, and a
 * redelivered notification being a true no-op rather than double-applying the transition.
 */
@SpringBootTest(
        properties = "app.subscription.apple.trusted-root-pem="
                + AppleNotificationControllerTest.TEST_ROOT_PEM_SINGLE_LINE)
@AutoConfigureMockMvc
@Transactional
class AppleNotificationControllerTest {

    static final String TEST_ROOT_PEM_SINGLE_LINE = "-----BEGIN CERTIFICATE-----"
            + "MIIBjjCCATOgAwIBAgIUNis+ALEwV8sADRCjroHVN3Y14yMwCgYIKoZIzj0EAwIw"
            + "HDEaMBgGA1UEAwwRUEFUSCBUZXN0IFJvb3QgQ0EwHhcNMjYxMjA0MTczMzI2WhcN"
            + "MzYxMjAxMTczMzI2WjAcMRowGAYDVQQDDBFQQVRIIFRlc3QgUm9vdCBDQTBZMBMG"
            + "ByqGSM49AgEGCCqGSM49AwEHA0IABIlPSY6GeLiYrWNmpaXCCAbmBzdR4r6YpZZ8"
            + "e6jSx/vkkNMN2GC08MteZN3IGC8B0/gyr2Am/mi3LG9YNOB4ztajUzBRMB0GA1Ud"
            + "DgQWBBTQzdYRN9hq8Nn/Jt+OvzQb3r7g5zAfBgNVHSMEGDAWgBTQzdYRN9hq8Nn/"
            + "Jt+OvzQb3r7g5zAPBgNVHRMBAf8EBTADAQH/MAoGCCqGSM49BAMCA0kAMEYCIQDO"
            + "1RuodujagOrgHlcPVTlIoe3WTFHm4i+Z6mgBCT8a+gIhANJkHtfYh6k4ahhL6m3+"
            + "tsyNifRBSZfYWZMk4K+YMob9"
            + "-----END CERTIFICATE-----";

    private static final String TEST_INTERMEDIATE_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBpjCCAUugAwIBAgIUNJzBJ0HTC4g0wVc2oyRyIF4ylLAwCgYIKoZIzj0EAwIw
            HDEaMBgGA1UEAwwRUEFUSCBUZXN0IFJvb3QgQ0EwHhcNMjYxMjA0MTczMzQ3WhcN
            MzYxMjAxMTczMzQ3WjAkMSIwIAYDVQQDDBlQQVRIIFRlc3QgSW50ZXJtZWRpYXRl
            IENBMFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE5AeCoKv7fMoyoE3iuvHK+qvh
            g2elvLaUFhnXQ4FIWAL2Qja1ZXdLWIOmZ0JgAymmlCZqgpdxhQ0lUw8dahZB7KNj
            MGEwDwYDVR0TAQH/BAUwAwEB/zAOBgNVHQ8BAf8EBAMCAQYwHQYDVR0OBBYEFC/R
            C2K5G2iAd55f1SYxC0orHKmMMB8GA1UdIwQYMBaAFNDN1hE32Grw2f8m346/NBve
            vuDnMAoGCCqGSM49BAMCA0kAMEYCIQDmTHqOwzd9akxUb3kPy0jdfRO131n7HNbn
            rE+JTLNiQAIhAIb1OECwxF5TusoQkVNA3/PEH3YcG8ToO0bZ/KI9IWJT
            -----END CERTIFICATE-----
            """;

    private static final String TEST_LEAF_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBgjCCASegAwIBAgIUBqDJUyqO+2yuT9cyMfxhrYXiv7UwCgYIKoZIzj0EAwIw
            JDEiMCAGA1UEAwwZUEFUSCBUZXN0IEludGVybWVkaWF0ZSBDQTAeFw0yNjEyMDQx
            NzMzNDdaFw0zNjEyMDExNzMzNDdaMBkxFzAVBgNVBAMMDlBBVEggVGVzdCBMZWFm
            MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE7tOGYSmQVqox4Hw7Hkk2E/XFNmcr
            zvv4a0GkdaimhMoX9rHhvgG9RhmFhI3n1CzBJxMP6LsfJ93i5PokNlrbXaNCMEAw
            HQYDVR0OBBYEFMVkxo2DTWL8DAQAoXqWeN9YWXucMB8GA1UdIwQYMBaAFC/RC2K5
            G2iAd55f1SYxC0orHKmMMAoGCCqGSM49BAMCA0kAMEYCIQDnQ951mr4T/WwIpayL
            BrAvzKCJ2DXkf/SBj/hYp+Zz3wIhALjTDa172KQ0iybVePArrbwVmNQdXJ0ocD+P
            uXL/RYkx
            -----END CERTIFICATE-----
            """;

    private static final String TEST_LEAF_PRIVATE_KEY_PEM = """
            -----BEGIN PRIVATE KEY-----
            MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQgjURzT/LZRSwAesEk
            HdCNfwT33wEYu4L9zyZCb+OCcDyhRANCAATu04ZhKZBWqjHgfDseSTYT9cU2ZyvO
            +/hrQaR1qKaEyhf2seG+Ab1GGYWEjefULMEnEw/oux8n3eLk+iQ2Wttd
            -----END PRIVATE KEY-----
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private SubscriptionPurchaseEventRepository purchaseEventRepository;

    private User createUser() {
        return userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), Role.INTERN));
    }

    private String buildSignedNotification(UUID userId, String originalTransactionId, String notificationUUID) throws Exception {
        return buildSignedNotification(userId, originalTransactionId, notificationUUID, "SUBSCRIBED", null, null);
    }

    /** General-purpose builder for every notificationType AppleNotificationProcessor handles.
     *  gracePeriodExpiresAtMillis, when non-null, attaches a signedRenewalInfo JWS carrying it
     *  (and autoRenewStatus=0) — the shape DID_FAIL_TO_RENEW/GRACE_PERIOD needs; every other
     *  notification type omits signedRenewalInfo entirely, exactly like Apple does for types
     *  that carry no renewal info. */
    /** Must match application.yml's app.subscription.apple.bundle-id default. */
    private static final String VALID_BUNDLE_ID = "com.youssefessamaly.path";

    private String buildSignedNotification(
            UUID userId, String originalTransactionId, String notificationUUID,
            String notificationType, String subtype, Long gracePeriodExpiresAtMillis
    ) throws Exception {
        return buildSignedNotification(userId, originalTransactionId, notificationUUID,
                notificationType, subtype, gracePeriodExpiresAtMillis, VALID_BUNDLE_ID);
    }

    private String buildSignedNotification(
            UUID userId, String originalTransactionId, String notificationUUID,
            String notificationType, String subtype, Long gracePeriodExpiresAtMillis, String bundleId
    ) throws Exception {
        return buildSignedNotification(userId, originalTransactionId, notificationUUID,
                notificationType, subtype, gracePeriodExpiresAtMillis, bundleId, "com.path.plus.monthly");
    }

    /** Must match application.yml's app.subscription.apple.product-id default. */
    private String buildSignedNotification(
            UUID userId, String originalTransactionId, String notificationUUID,
            String notificationType, String subtype, Long gracePeriodExpiresAtMillis, String bundleId,
            String productId
    ) throws Exception {
        long expiresAtMillis = Instant.now().plus(30, ChronoUnit.DAYS).toEpochMilli();

        String transactionJws = sign(Map.of(
                "originalTransactionId", originalTransactionId,
                "productId", productId,
                "bundleId", bundleId,
                "expiresDate", expiresAtMillis,
                "appAccountToken", userId.toString(),
                "environment", "Sandbox"
        ));

        Map<String, Object> data = new HashMap<>();
        data.put("signedTransactionInfo", transactionJws);
        if (gracePeriodExpiresAtMillis != null) {
            String renewalJws = sign(Map.of(
                    "autoRenewStatus", 0,
                    "gracePeriodExpiresDate", gracePeriodExpiresAtMillis
            ));
            data.put("signedRenewalInfo", renewalJws);
        }

        Map<String, Object> notification = new HashMap<>();
        notification.put("notificationType", notificationType);
        notification.put("notificationUUID", notificationUUID);
        notification.put("data", data);
        if (subtype != null) {
            notification.put("subtype", subtype);
        }
        return sign(notification);
    }

    private void postNotification(String signedPayload) throws Exception {
        mockMvc.perform(post("/api/v1/webhooks/apple/app-store-notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedPayload", signedPayload))))
                .andExpect(status().isOk());
    }

    private String sign(Map<String, Object> claims) throws Exception {
        ECPrivateKey privateKey = parsePrivateKey(TEST_LEAF_PRIVATE_KEY_PEM);
        List<Base64> x5c = List.of(
                Base64.encode(parseCertificate(TEST_LEAF_PEM).getEncoded()),
                Base64.encode(parseCertificate(TEST_INTERMEDIATE_PEM).getEncoded())
        );

        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder();
        claims.forEach(builder::claim);

        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256)
                .type(JOSEObjectType.JWT)
                .x509CertChain(x5c)
                .build();
        SignedJWT signedJWT = new SignedJWT(header, builder.build());
        signedJWT.sign(new ECDSASigner(privateKey));
        return signedJWT.serialize();
    }

    private ECPrivateKey parsePrivateKey(String pem) throws Exception {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] der = java.util.Base64.getDecoder().decode(base64);
        KeyFactory keyFactory = KeyFactory.getInstance("EC");
        return (ECPrivateKey) keyFactory.generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private X509Certificate parseCertificate(String pem) throws Exception {
        String base64 = pem.replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", "")
                .replaceAll("\\s", "");
        byte[] der = java.util.Base64.getDecoder().decode(base64);
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        return (X509Certificate) factory.generateCertificate(new java.io.ByteArrayInputStream(der));
    }

    @Test
    void subscribedNotificationCreatesAnActiveSubscriptionAttributedToTheAppAccountToken() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String notificationUUID = UUID.randomUUID().toString();

        String signedPayload = buildSignedNotification(user.getId(), originalTransactionId, notificationUUID);

        mockMvc.perform(post("/api/v1/webhooks/apple/app-store-notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedPayload", signedPayload))))
                .andExpect(status().isOk());

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getUserId()).isEqualTo(user.getId());
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void redeliveredNotificationDoesNotDoubleApplyTheTransition() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String notificationUUID = UUID.randomUUID().toString();

        String signedPayload = buildSignedNotification(user.getId(), originalTransactionId, notificationUUID);
        String body = objectMapper.writeValueAsString(Map.of("signedPayload", signedPayload));

        mockMvc.perform(post("/api/v1/webhooks/apple/app-store-notifications")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/webhooks/apple/app-store-notifications")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        assertThat(purchaseEventRepository.findByProviderEventId(notificationUUID)).isPresent();
        // The unique index on (platform, original_transaction_id) already guarantees this at
        // the DB level; asserting it here documents the intent of the test.
        assertThat(subscriptionRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId())).hasSize(1);
    }

    @Test
    void malformedSignedPayloadIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/webhooks/apple/app-store-notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedPayload", "not-a-jws"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void notificationForADifferentAppsBundleIdIsIgnored() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        String signedPayload = buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(),
                "SUBSCRIBED", null, null, "com.some.other.app");

        postNotification(signedPayload);

        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isEmpty();
    }

    @Test
    void notificationForAnUnrelatedProductIsIgnored() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        String signedPayload = buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(),
                "SUBSCRIBED", null, null, VALID_BUNDLE_ID, "com.some.other.subscription");

        postNotification(signedPayload);

        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isEmpty();
    }

    // ===== Lifecycle transitions (renewal, grace period, expiry, refund, revoke) =====

    @Test
    void didRenewNotificationRenewsAnActiveSubscription() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        postNotification(buildSignedNotification(user.getId(), originalTransactionId, UUID.randomUUID().toString()));
        UserSubscription afterSubscribe = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        OffsetDateTime firstPeriodEnd = afterSubscribe.getCurrentPeriodEnd();

        postNotification(buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(), "DID_RENEW", null, null));

        UserSubscription renewed = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(renewed.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(renewed.getCurrentPeriodEnd()).isAfterOrEqualTo(firstPeriodEnd);
    }

    @Test
    void didFailToRenewWithGracePeriodSubtypeEntersGraceStatus() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();
        long gracePeriodExpiresAtMillis = Instant.now().plus(3, ChronoUnit.DAYS).toEpochMilli();

        postNotification(buildSignedNotification(user.getId(), originalTransactionId, UUID.randomUUID().toString()));
        postNotification(buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(),
                "DID_FAIL_TO_RENEW", "GRACE_PERIOD", gracePeriodExpiresAtMillis));

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.GRACE);
        assertThat(subscription.getGracePeriodEnd())
                .isEqualTo(Instant.ofEpochMilli(gracePeriodExpiresAtMillis).atOffset(ZoneOffset.UTC));
        // GRACE still grants PATH Plus access (see EntitlementService/SubscriptionStatus docs).
    }

    @Test
    void didFailToRenewWithoutGracePeriodExpiresTheSubscription() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        postNotification(buildSignedNotification(user.getId(), originalTransactionId, UUID.randomUUID().toString()));
        postNotification(buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(),
                "DID_FAIL_TO_RENEW", null, null));

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    void expiredNotificationExpiresTheSubscription() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        postNotification(buildSignedNotification(user.getId(), originalTransactionId, UUID.randomUUID().toString()));
        postNotification(buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(), "EXPIRED", null, null));

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    void refundNotificationRevokesTheSubscription() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        postNotification(buildSignedNotification(user.getId(), originalTransactionId, UUID.randomUUID().toString()));
        postNotification(buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(), "REFUND", null, null));

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.REVOKED);
        assertThat(subscription.getRevokedReason()).contains("REFUND");
    }

    @Test
    void revokeNotificationRevokesTheSubscription() throws Exception {
        User user = createUser();
        String originalTransactionId = "txn-" + UUID.randomUUID();

        postNotification(buildSignedNotification(user.getId(), originalTransactionId, UUID.randomUUID().toString()));
        postNotification(buildSignedNotification(
                user.getId(), originalTransactionId, UUID.randomUUID().toString(), "REVOKE", null, null));

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.REVOKED);
    }

}
