package com.internplatform.subscription;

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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Uses the same self-generated PATH-Test certificate chain as AppleNotificationControllerTest/
 * AppleJwsVerifierTest (copied rather than shared — this codebase's established convention for
 * these Apple-signing test fixtures is per-test-class duplication, not a shared utility) for
 * the confirm-purchase tests specifically; every other test in this class predates that need
 * and is unaffected by the property override.
 */
@SpringBootTest(
        properties = "app.subscription.apple.trusted-root-pem="
                + InternSubscriptionControllerTest.TEST_ROOT_PEM_SINGLE_LINE)
@AutoConfigureMockMvc
@Transactional
class InternSubscriptionControllerTest {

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

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    private RequestPostProcessor asUser(User user) {
        Consumer<Jwt.Builder> claims = builder -> builder
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name());
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(claims)
                .authorities(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    /** Must match application.yml's app.subscription.apple.bundle-id default. */
    private static final String VALID_BUNDLE_ID = "com.youssefessamaly.path";

    /** A signed StoreKit 2 transaction JWS, exactly the shape confirm-purchase expects as
     *  signedTransactionInfo — same test certificate chain as AppleNotificationControllerTest. */
    private String signedTransaction(String originalTransactionId, UUID appAccountUserId) throws Exception {
        return signedTransaction(originalTransactionId, appAccountUserId, VALID_BUNDLE_ID);
    }

    private String signedTransaction(String originalTransactionId, UUID appAccountUserId, String bundleId) throws Exception {
        return signedTransaction(originalTransactionId, appAccountUserId, bundleId, "com.path.plus.monthly");
    }

    /** Must match application.yml's app.subscription.apple.product-id default. */
    private String signedTransaction(
            String originalTransactionId, UUID appAccountUserId, String bundleId, String productId
    ) throws Exception {
        long expiresAtMillis = Instant.now().plus(30, ChronoUnit.DAYS).toEpochMilli();
        Map<String, Object> claims = new java.util.HashMap<>(Map.of(
                "originalTransactionId", originalTransactionId,
                "transactionId", "txnid-" + UUID.randomUUID(),
                "productId", productId,
                "bundleId", bundleId,
                "expiresDate", expiresAtMillis,
                "environment", "Sandbox"
        ));
        if (appAccountUserId != null) {
            claims.put("appAccountToken", appAccountUserId.toString());
        }
        return sign(claims);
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

    private String confirmPurchaseUrl() {
        return "/api/v1/intern/subscriptions/confirm-purchase";
    }

    @Test
    void statusForUserWithNoSubscriptionIsInactive() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/intern/subscriptions/status").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void statusReflectsAnExistingActiveSubscription() throws Exception {
        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        mockMvc.perform(get("/api/v1/intern/subscriptions/status").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void syncWithNoRealAppStoreCredentialsReturnsCurrentStatusUnchanged() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(post("/api/v1/intern/subscriptions/sync")
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("originalTransactionId", "txn-123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void companyUserCannotAccessInternSubscriptionEndpoints() throws Exception {
        User company = createUser(Role.COMPANY);

        mockMvc.perform(get("/api/v1/intern/subscriptions/status").with(asUser(company)))
                .andExpect(status().isForbidden());
    }

    // ===== confirm-purchase =====

    @Test
    void confirmingAFreshVerifiedPurchaseGrantsEntitlement() throws Exception {
        User intern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String signedTransaction = signedTransaction(originalTransactionId, intern.getId());

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("ENTITLED"))
                .andExpect(jsonPath("$.entitlement.active").value(true));

        UserSubscription subscription = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(subscription.getUserId()).isEqualTo(intern.getId());
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void confirmingAPurchaseWithNoAppAccountTokenReturnsOwnershipConflict() throws Exception {
        User intern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String signedTransaction = signedTransaction(originalTransactionId, null);

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("OWNERSHIP_CONFLICT"))
                .andExpect(jsonPath("$.entitlement").doesNotExist());

        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isEmpty();
    }

    @Test
    void confirmingAPurchaseWithAnotherUsersAppAccountTokenReturnsOwnershipConflict() throws Exception {
        User intern = createUser(Role.INTERN);
        User otherIntern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();
        // Signed with someone else's appAccountToken — the authenticated caller below is intern,
        // not otherIntern.
        String signedTransaction = signedTransaction(originalTransactionId, otherIntern.getId());

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("OWNERSHIP_CONFLICT"));

        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isEmpty();
    }

    @Test
    void confirmingATransactionAlreadyOwnedByAnotherAccountReturnsOwnershipConflictAndLeavesItUntouched() throws Exception {
        User owner = createUser(Role.INTERN);
        User attacker = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        subscriptionRepository.saveAndFlush(new UserSubscription(
                owner.getId(), SubscriptionPlatform.APPLE_APP_STORE, "com.path.plus.monthly",
                originalTransactionId, SubscriptionStatus.ACTIVE, SubscriptionEnvironment.SANDBOX,
                now, now.plusDays(30), true));

        // appAccountToken correctly matches the caller (attacker) — e.g. the same Apple ID is
        // shared across two PATH accounts — but this originalTransactionId is already owner's.
        String signedTransaction = signedTransaction(originalTransactionId, attacker.getId());

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(attacker))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("OWNERSHIP_CONFLICT"));

        UserSubscription unchanged = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(unchanged.getUserId()).isEqualTo(owner.getId());
    }

    @Test
    void confirmingTheSameTransactionTwiceIsIdempotent() throws Exception {
        User intern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String signedTransaction = signedTransaction(originalTransactionId, intern.getId());
        String body = objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction));

        mockMvc.perform(post(confirmPurchaseUrl()).with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("ENTITLED"));
        mockMvc.perform(post(confirmPurchaseUrl()).with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("ENTITLED"));

        assertThat(subscriptionRepository.findAllByUserIdOrderByCreatedAtDesc(intern.getId())).hasSize(1);
    }

    @Test
    void replayingAnAlreadyRevokedTransactionDoesNotResurrectIt() throws Exception {
        User intern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UserSubscription revoked = new UserSubscription(
                intern.getId(), SubscriptionPlatform.APPLE_APP_STORE, "com.path.plus.monthly",
                originalTransactionId, SubscriptionStatus.ACTIVE, SubscriptionEnvironment.SANDBOX,
                now.minusDays(10), now.plusDays(20), true);
        revoked.revoke("Refunded");
        subscriptionRepository.saveAndFlush(revoked);

        String signedTransaction = signedTransaction(originalTransactionId, intern.getId());

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("ENTITLED"))
                .andExpect(jsonPath("$.entitlement.active").value(false));

        UserSubscription stillRevoked = subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId)
                .orElseThrow();
        assertThat(stillRevoked.getStatus()).isEqualTo(SubscriptionStatus.REVOKED);
    }

    @Test
    void malformedSignedTransactionInfoIsRejected() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", "not-a-jws"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void confirmingATransactionForADifferentAppsBundleIdIsRejected() throws Exception {
        User intern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String signedTransaction = signedTransaction(originalTransactionId, intern.getId(), "com.some.other.app");

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isBadRequest());

        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isEmpty();
    }

    @Test
    void confirmingATransactionForAnUnrelatedProductIsRejected() throws Exception {
        User intern = createUser(Role.INTERN);
        String originalTransactionId = "txn-" + UUID.randomUUID();
        String signedTransaction = signedTransaction(
                originalTransactionId, intern.getId(), VALID_BUNDLE_ID, "com.some.other.subscription");

        mockMvc.perform(post(confirmPurchaseUrl())
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("signedTransactionInfo", signedTransaction))))
                .andExpect(status().isBadRequest());

        assertThat(subscriptionRepository
                .findByPlatformAndOriginalTransactionId(SubscriptionPlatform.APPLE_APP_STORE, originalTransactionId))
                .isEmpty();
    }
}
