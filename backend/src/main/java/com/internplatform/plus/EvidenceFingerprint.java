package com.internplatform.plus;

import com.internplatform.internprofile.InternCvSkillEvidence;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

/** Shared by every Plus-intelligence feature that caches a result derived from an intern's CV
 *  evidence (cv.CvIntelligenceService, fit.InternshipFitService) — a SHA-256 of the intern's
 *  sorted (skillId, evidenceStrength) pairs, so a cached result is only ever regenerated when
 *  the underlying evidence actually changes. */
public final class EvidenceFingerprint {

    private EvidenceFingerprint() {
    }

    public static String compute(List<InternCvSkillEvidence> evidence) {
        String joined = evidence.stream()
                .map(e -> e.getSkillId() + ":" + e.getEvidenceStrength())
                .sorted()
                .collect(Collectors.joining("|"));
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(joined.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 must be available", error);
        }
    }
}
