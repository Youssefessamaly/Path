package com.internplatform.plus.cv;

import com.internplatform.internprofile.EvidenceStrength;
import com.internplatform.internprofile.InternCvSkillEvidence;
import com.internplatform.internprofile.InternCvSkillEvidenceRepository;
import com.internplatform.internprofile.Skill;
import com.internplatform.internprofile.SkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Grounded exclusively in InternCvSkillEvidence — never fabricates a skill the intern's CV
 * doesn't actually support. Deliberately rule-based rather than AI-generated for this
 * increment: EvidenceStrength (STRONG/MODERATE/WEAK) is already a deterministic signal (see
 * EvidenceStrength's own Javadoc — "never inferred by AI/ML"), so ranking and grouping by it
 * needs no model call, costs nothing per request, and carries zero hallucination risk. A
 * model-backed version (replacing buildAnalysis's rule-based grouping with an
 * AnthropicMessagesClient-backed call, following the exact disabled-by-default
 * @ConditionalOnProperty pattern used in com.internplatform.screening.ai) is a reasonable
 * future increment, not required to satisfy "CV Intelligence Pro using existing grounded CV
 * evidence" today.
 *
 * modelVersion is stored as "rule-based-v1" so a future AI-backed version is trivially
 * distinguishable in stored rows without a migration.
 */
@Service
public class CvIntelligenceService {

    static final String MODEL_VERSION = "rule-based-v1";

    private final InternCvSkillEvidenceRepository evidenceRepository;
    private final CvAnalysisRepository analysisRepository;
    private final SkillRepository skillRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public CvIntelligenceService(
            InternCvSkillEvidenceRepository evidenceRepository,
            CvAnalysisRepository analysisRepository,
            SkillRepository skillRepository
    ) {
        this.evidenceRepository = evidenceRepository;
        this.analysisRepository = analysisRepository;
        this.skillRepository = skillRepository;
    }

    @Transactional
    public CvAnalysisResult getOrGenerate(UUID internProfileId) {
        List<InternCvSkillEvidence> evidence = evidenceRepository.findAllByInternProfileId(internProfileId);
        String fingerprint = computeFingerprint(evidence);

        return analysisRepository.findFirstByInternProfileIdOrderByCreatedAtDesc(internProfileId)
                .filter(cached -> cached.getEvidenceFingerprint().equals(fingerprint))
                .map(cached -> parse(cached.getAnalysisJson()))
                .orElseGet(() -> {
                    CvAnalysisResult result = buildAnalysis(evidence);
                    analysisRepository.save(new CvAnalysis(internProfileId, fingerprint, toJson(result), MODEL_VERSION));
                    return result;
                });
    }

    String computeFingerprint(List<InternCvSkillEvidence> evidence) {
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

    private CvAnalysisResult buildAnalysis(List<InternCvSkillEvidence> evidence) {
        Map<UUID, String> skillNamesById = skillRepository
                .findAllById(evidence.stream().map(InternCvSkillEvidence::getSkillId).toList())
                .stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getName));

        List<SkillInsight> strong = toInsights(evidence, skillNamesById, EvidenceStrength.STRONG);
        List<SkillInsight> areasToStrengthen = evidence.stream()
                .filter(e -> e.getEvidenceStrength() != EvidenceStrength.STRONG)
                .sorted(Comparator.comparing(e -> skillNamesById.getOrDefault(e.getSkillId(), "")))
                .map(e -> toInsight(e, skillNamesById))
                .toList();

        String summary = evidence.isEmpty()
                ? "No CV evidence found yet — upload or update your CV to get a PATH Plus analysis."
                : "You have %d skill(s) backed by strong, demonstrated evidence and %d area(s) that could use stronger evidence."
                        .formatted(strong.size(), areasToStrengthen.size());

        return new CvAnalysisResult(strong, areasToStrengthen, summary);
    }

    private List<SkillInsight> toInsights(List<InternCvSkillEvidence> evidence, Map<UUID, String> names, EvidenceStrength strength) {
        return evidence.stream()
                .filter(e -> e.getEvidenceStrength() == strength)
                .sorted(Comparator.comparing(e -> names.getOrDefault(e.getSkillId(), "")))
                .map(e -> toInsight(e, names))
                .toList();
    }

    private SkillInsight toInsight(InternCvSkillEvidence evidence, Map<UUID, String> names) {
        return new SkillInsight(
                evidence.getSkillId(), names.get(evidence.getSkillId()),
                evidence.getEvidenceStrength(), evidence.getTextReference());
    }

    private String toJson(CvAnalysisResult result) {
        return objectMapper.writeValueAsString(result);
    }

    private CvAnalysisResult parse(String json) {
        return objectMapper.readValue(json, CvAnalysisResult.class);
    }
}
