package com.internplatform.subscription.apple;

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
import tools.jackson.databind.JsonNode;

import java.security.KeyFactory;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises AppleJwsVerifier's real signature + chain-of-trust logic end to end, using a
 * self-generated test certificate chain (PATH Test Root CA -> PATH Test Intermediate CA -> PATH
 * Test Leaf, all ES256/P-256, generated once with OpenSSL — see
 * src/test/resources/apple-test-chain/) substituted in as the trusted root via
 * app.subscription.apple.trusted-root-pem. Apple's real root obviously can't be used here since
 * nobody outside Apple holds its private key; this test fixture is what makes the verifier's
 * actual cryptographic logic testable at all, rather than only ever exercised against real
 * Apple sandbox traffic.
 */
@SpringBootTest(
        properties = "app.subscription.apple.trusted-root-pem=" + AppleJwsVerifierTest.TEST_ROOT_PEM_SINGLE_LINE)
class AppleJwsVerifierTest {

    /** @SpringBootTest(properties=...) is parsed with java.util.Properties.load, which treats
     *  a raw newline as ending the value — so unlike every other PEM constant below (parsed by
     *  our own code, where real newlines are fine), this one must stay on a single line. */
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

    /** Self-signed, unrelated to the PATH Test Root CA above — used to prove a chain that
     *  doesn't terminate at our trusted root is rejected even though its own signature is
     *  internally valid. */
    private static final String UNTRUSTED_SELF_SIGNED_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBljCCATugAwIBAgIULR0eFCUruVuZeBg8VcJCFECgoGswCgYIKoZIzj0EAwIw
            IDEeMBwGA1UEAwwVVW50cnVzdGVkIFNlbGYgU2lnbmVkMB4XDTI2MTIwNDE3MzUy
            MFoXDTM2MTIwMTE3MzUyMFowIDEeMBwGA1UEAwwVVW50cnVzdGVkIFNlbGYgU2ln
            bmVkMFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE4mKgCpqUOSkzD8YH2BiTxAfs
            c5ux/HLvwjy4b/u64qSnm7eDheTgcqXnX/6T7tf829ifZBC+s6dmXc8vbTeX6qNT
            MFEwHQYDVR0OBBYEFPiYjDy9tXmtfxxJmbr+uKPzrQbZMB8GA1UdIwQYMBaAFPiY
            jDy9tXmtfxxJmbr+uKPzrQbZMA8GA1UdEwEB/wQFMAMBAf8wCgYIKoZIzj0EAwID
            SQAwRgIhAK05QaCHvi10ZdnPbVFI7y692tiEcqllEGfDzCPudY8nAiEA9LYscu0A
            jPx25ESx0DZNUxTh6sQlImBhH5/DGUzIJY4=
            -----END CERTIFICATE-----
            """;

    private static final String UNTRUSTED_PRIVATE_KEY_PEM = """
            -----BEGIN PRIVATE KEY-----
            MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQgRgzgsI/y6p81GJ4I
            BvtqgjR4dowNnz6GZ7Lrh0Y224uhRANCAATiYqAKmpQ5KTMPxgfYGJPEB+xzm7H8
            cu/CPLhv+7ripKebt4OF5OBypedf/pPu1/zb2J9kEL6zp2Zdzy9tN5fq
            -----END PRIVATE KEY-----
            """;

    @Autowired
    private AppleJwsVerifier verifier;

    @Test
    void validJwsSignedByTrustedChainVerifiesAndDecodesThePayload() throws Exception {
        String jws = sign(TEST_LEAF_PRIVATE_KEY_PEM, List.of(TEST_LEAF_PEM, TEST_INTERMEDIATE_PEM),
                new JWTClaimsSet.Builder().claim("notificationType", "SUBSCRIBED").build());

        JsonNode decoded = verifier.verifyAndDecode(jws);

        assertThat(decoded.path("notificationType").asText()).isEqualTo("SUBSCRIBED");
    }

    @Test
    void tamperedPayloadFailsVerification() throws Exception {
        String jws = sign(TEST_LEAF_PRIVATE_KEY_PEM, List.of(TEST_LEAF_PEM, TEST_INTERMEDIATE_PEM),
                new JWTClaimsSet.Builder().claim("notificationType", "SUBSCRIBED").build());

        String[] parts = jws.split("\\.");
        // Flip the payload segment to something else, re-assemble with the original (now
        // mismatched) signature.
        String tamperedPayload = Base64.encode("{\"notificationType\":\"REFUND\"}").toString()
                .replace("=", "");
        String tamperedJws = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThatThrownBy(() -> verifier.verifyAndDecode(tamperedJws))
                .isInstanceOf(AppleJwsVerificationException.class);
    }

    @Test
    void chainThatDoesNotTerminateAtTheTrustedRootIsRejected() throws Exception {
        String jws = sign(UNTRUSTED_PRIVATE_KEY_PEM, List.of(UNTRUSTED_SELF_SIGNED_PEM),
                new JWTClaimsSet.Builder().claim("notificationType", "SUBSCRIBED").build());

        assertThatThrownBy(() -> verifier.verifyAndDecode(jws))
                .isInstanceOf(AppleJwsVerificationException.class)
                .hasMessageContaining("trusted Apple root");
    }

    @Test
    void jwsWithNoX5cHeaderIsRejected() throws Exception {
        ECPrivateKey privateKey = parsePrivateKey(TEST_LEAF_PRIVATE_KEY_PEM);
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256).type(JOSEObjectType.JWT).build();
        SignedJWT signedJWT = new SignedJWT(header, new JWTClaimsSet.Builder().claim("x", "y").build());
        signedJWT.sign(new ECDSASigner(privateKey));

        assertThatThrownBy(() -> verifier.verifyAndDecode(signedJWT.serialize()))
                .isInstanceOf(AppleJwsVerificationException.class)
                .hasMessageContaining("x5c");
    }

    private String sign(String privateKeyPem, List<String> x5cCertPemsLeafFirst, JWTClaimsSet claims) throws Exception {
        ECPrivateKey privateKey = parsePrivateKey(privateKeyPem);
        List<Base64> x5c = x5cCertPemsLeafFirst.stream()
                .map(this::parseCertificate)
                .map(cert -> {
                    try {
                        return Base64.encode(cert.getEncoded());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                })
                .toList();

        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256)
                .type(JOSEObjectType.JWT)
                .x509CertChain(x5c)
                .build();
        SignedJWT signedJWT = new SignedJWT(header, claims);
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

    private X509Certificate parseCertificate(String pem) {
        try {
            String base64 = pem.replace("-----BEGIN CERTIFICATE-----", "")
                    .replace("-----END CERTIFICATE-----", "")
                    .replaceAll("\\s", "");
            byte[] der = java.util.Base64.getDecoder().decode(base64);
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            return (X509Certificate) factory.generateCertificate(new java.io.ByteArrayInputStream(der));
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
    }
}
