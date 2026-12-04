package com.internplatform.subscription.apple;

import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.util.Base64;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.security.PublicKey;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.ParseException;
import java.util.List;

/**
 * Verifies an Apple-signed JWS (the top-level App Store Server Notifications V2 envelope, and
 * each nested signedTransactionInfo/signedRenewalInfo) by walking its x5c certificate chain
 * back to Apple's own Root CA — the standard verification Apple documents for Server
 * Notifications V2, independent of any App Store Connect credentials (the root certificate is
 * public). Deliberately does not perform OCSP/CRL revocation checking; that is a known,
 * accepted scope cut while this integration only runs against Apple's sandbox environment (see
 * the PATH Plus implementation plan, Phase 1).
 */
@Component
public class AppleJwsVerifier {

    /**
     * Apple Root CA - G3, fetched from https://www.apple.com/certificateauthority/AppleRootCA-G3.cer
     * (SHA-256 fingerprint 63:34:3A:BF:B8:9A:6A:03:EB:B5:7E:9B:3F:5F:A7:BE:7C:4F:5C:75:6F:30:17:B3:A8:C4:88:C3:65:3E:91:79,
     * matching Apple's published fingerprint). This is a public certificate, safe to embed in
     * source; it is the trust anchor every Apple-signed JWS in this integration is validated
     * against.
     */
    private static final String APPLE_ROOT_CA_G3_PEM = """
            -----BEGIN CERTIFICATE-----
            MIICQzCCAcmgAwIBAgIILcX8iNLFS5UwCgYIKoZIzj0EAwMwZzEbMBkGA1UEAwwS
            QXBwbGUgUm9vdCBDQSAtIEczMSYwJAYDVQQLDB1BcHBsZSBDZXJ0aWZpY2F0aW9u
            IEF1dGhvcml0eTETMBEGA1UECgwKQXBwbGUgSW5jLjELMAkGA1UEBhMCVVMwHhcN
            MTQwNDMwMTgxOTA2WhcNMzkwNDMwMTgxOTA2WjBnMRswGQYDVQQDDBJBcHBsZSBS
            b290IENBIC0gRzMxJjAkBgNVBAsMHUFwcGxlIENlcnRpZmljYXRpb24gQXV0aG9y
            aXR5MRMwEQYDVQQKDApBcHBsZSBJbmMuMQswCQYDVQQGEwJVUzB2MBAGByqGSM49
            AgEGBSuBBAAiA2IABJjpLz1AcqTtkyJygRMc3RCV8cWjTnHcFBbZDuWmBSp3ZHtf
            TjjTuxxEtX/1H7YyYl3J6YRbTzBPEVoA/VhYDKX1DyxNB0cTddqXl5dvMVztK517
            IDvYuVTZXpmkOlEKMaNCMEAwHQYDVR0OBBYEFLuw3qFYM4iapIqZ3r6966/ayySr
            MA8GA1UdEwEB/wQFMAMBAf8wDgYDVR0PAQH/BAQDAgEGMAoGCCqGSM49BAMDA2gA
            MGUCMQCD6cHEFl4aXTQY2e3v9GwOAEZLuN+yRhHFD/3meoyhpmvOwgPUnPWTxnS4
            at+qIxUCMG1mihDK1A3UT82NQz60imOlM27jbdoXt2QfyFMm+YhidDkLF1vLUagM
            6BgD56KyKA==
            -----END CERTIFICATE-----
            """;

    private final X509Certificate trustedRoot;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** trustedRootPemOverride exists only so tests can substitute a self-signed test root
     *  instead of the real Apple one (which obviously can't be used to mint a test-signed
     *  JWS) — left unset, every real environment verifies against the embedded Apple root. */
    public AppleJwsVerifier(
            @Value("${app.subscription.apple.trusted-root-pem:}") String trustedRootPemOverride
    ) {
        String pem = (trustedRootPemOverride == null || trustedRootPemOverride.isBlank())
                ? APPLE_ROOT_CA_G3_PEM
                : trustedRootPemOverride;
        this.trustedRoot = parseCertificate(stripPem(pem));
    }

    /** Verifies the JWS signature and its x5c chain of trust, then returns the decoded JSON
     *  payload. Used identically for the outer notification envelope and for the nested
     *  signedTransactionInfo/signedRenewalInfo strings — all three are independently signed
     *  JWS compact strings in Apple's format. */
    public JsonNode verifyAndDecode(String compactJws) {
        SignedJWT signedJWT = parseJws(compactJws);
        List<com.nimbusds.jose.util.Base64> chain = signedJWT.getHeader().getX509CertChain();
        if (chain == null || chain.isEmpty()) {
            throw new AppleJwsVerificationException("JWS header has no x5c certificate chain");
        }

        List<X509Certificate> certificates = chain.stream().map(this::parseCertificate).toList();
        verifyChainOfTrust(certificates);
        verifySignature(signedJWT, certificates.get(0).getPublicKey());

        return objectMapper.readTree(signedJWT.getPayload().toString());
    }

    private SignedJWT parseJws(String compactJws) {
        try {
            return SignedJWT.parse(compactJws);
        } catch (ParseException error) {
            throw new AppleJwsVerificationException("Malformed JWS", error);
        }
    }

    private void verifySignature(SignedJWT signedJWT, PublicKey leafPublicKey) {
        try {
            ECDSAVerifier verifier = new ECDSAVerifier((java.security.interfaces.ECPublicKey) leafPublicKey);
            if (!signedJWT.verify(verifier)) {
                throw new AppleJwsVerificationException("JWS signature did not verify against the leaf certificate");
            }
        } catch (ClassCastException | com.nimbusds.jose.JOSEException error) {
            throw new AppleJwsVerificationException("Unable to verify JWS signature", error);
        }
    }

    /** Each certificate must be signed by the next one up the chain, and the chain must
     *  terminate at a certificate signed by our embedded Apple Root CA G3 key — whether or not
     *  the root certificate itself is included as the last chain entry (Apple sometimes omits
     *  it, since the root is assumed to already be trusted out-of-band). */
    private void verifyChainOfTrust(List<X509Certificate> certificates) {
        for (X509Certificate certificate : certificates) {
            try {
                certificate.checkValidity();
            } catch (java.security.cert.CertificateExpiredException | java.security.cert.CertificateNotYetValidException error) {
                throw new AppleJwsVerificationException("Certificate in x5c chain is not currently valid", error);
            }
        }

        for (int i = 0; i < certificates.size() - 1; i++) {
            verifySignedBy(certificates.get(i), certificates.get(i + 1).getPublicKey());
        }

        X509Certificate lastInChain = certificates.get(certificates.size() - 1);
        if (certificatesEqual(lastInChain, trustedRoot)) {
            return;
        }
        // Root not included in the chain — the last intermediate must itself be signed
        // directly by the trusted root's key.
        verifySignedBy(lastInChain, trustedRoot.getPublicKey());
    }

    private void verifySignedBy(X509Certificate certificate, PublicKey issuerPublicKey) {
        try {
            certificate.verify(issuerPublicKey);
        } catch (Exception error) {
            throw new AppleJwsVerificationException(
                    "Certificate chain does not terminate at a trusted Apple root", error);
        }
    }

    private boolean certificatesEqual(X509Certificate a, X509Certificate b) {
        try {
            return java.util.Arrays.equals(a.getEncoded(), b.getEncoded());
        } catch (CertificateException error) {
            return false;
        }
    }

    private X509Certificate parseCertificate(com.nimbusds.jose.util.Base64 base64) {
        return parseCertificate(base64.decode());
    }

    private X509Certificate parseCertificate(byte[] derBytes) {
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            return (X509Certificate) factory.generateCertificate(new ByteArrayInputStream(derBytes));
        } catch (CertificateException error) {
            throw new AppleJwsVerificationException("Unable to parse X.509 certificate", error);
        }
    }

    private byte[] stripPem(String pem) {
        String base64 = pem
                .replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", "")
                .replaceAll("\\s", "");
        return Base64.from(base64).decode();
    }
}
