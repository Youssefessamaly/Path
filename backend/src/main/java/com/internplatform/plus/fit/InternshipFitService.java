package com.internplatform.plus.fit;

import com.internplatform.internprofile.InternCvSkillEvidence;
import com.internplatform.internprofile.InternCvSkillEvidenceRepository;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internprofile.Skill;
import com.internplatform.plus.EvidenceFingerprint;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Intern-side matching ONLY: an internship's public target skills (Internship.getSkills(), the
 * same field shown to every browsing intern) against the intern's own CV evidence. Zero import
 * of com.internplatform.screening — never reads a company's private ScreeningProfile or
 * InternshipRubric (recruiter-only), enforced by an ArchUnit test, not just this comment.
 * Deliberately rule-based, same reasoning as CvIntelligenceService.
 */
@Service
public class InternshipFitService {

    static final String MODEL_VERSION = "rule-based-v1";

    private final InternshipRepository internshipRepository;
    private final InternCvSkillEvidenceRepository evidenceRepository;
    private final InternshipFitRepository fitRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public InternshipFitService(
            InternshipRepository internshipRepository,
            InternCvSkillEvidenceRepository evidenceRepository,
            InternshipFitRepository fitRepository
    ) {
        this.internshipRepository = internshipRepository;
        this.evidenceRepository = evidenceRepository;
        this.fitRepository = fitRepository;
    }

    @Transactional
    public InternshipFitResult getOrGenerate(UUID internProfileId, UUID internshipId) {
        Internship internship = internshipRepository.findById(internshipId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Internship not found"));

        List<InternCvSkillEvidence> evidence = evidenceRepository.findAllByInternProfileId(internProfileId);
        String fingerprint = EvidenceFingerprint.compute(evidence);

        return fitRepository.findByInternProfileIdAndInternshipId(internProfileId, internshipId)
                .filter(cached -> cached.getEvidenceFingerprint().equals(fingerprint))
                .map(cached -> parse(cached.getAnalysisJson()))
                .orElseGet(() -> {
                    InternshipFitResult result = buildFit(internship, evidence);
                    InternshipFitAnalysis analysis = fitRepository
                            .findByInternProfileIdAndInternshipId(internProfileId, internshipId)
                            .orElseGet(() -> new InternshipFitAnalysis(internProfileId, internshipId));
                    analysis.update(result.fitScore(), toJson(result), fingerprint, MODEL_VERSION);
                    fitRepository.save(analysis);
                    return result;
                });
    }

    private InternshipFitResult buildFit(Internship internship, List<InternCvSkillEvidence> evidence) {
        Set<UUID> evidencedSkillIds = evidence.stream().map(InternCvSkillEvidence::getSkillId).collect(Collectors.toSet());
        Set<Skill> targetSkills = internship.getSkills();

        List<MatchedSkill> matched = targetSkills.stream()
                .filter(skill -> evidencedSkillIds.contains(skill.getId()))
                .sorted(Comparator.comparing(Skill::getName))
                .map(skill -> new MatchedSkill(skill.getId(), skill.getName()))
                .toList();
        List<MatchedSkill> missing = targetSkills.stream()
                .filter(skill -> !evidencedSkillIds.contains(skill.getId()))
                .sorted(Comparator.comparing(Skill::getName))
                .map(skill -> new MatchedSkill(skill.getId(), skill.getName()))
                .toList();

        int fitScore = targetSkills.isEmpty() ? 0 : (matched.size() * 100) / targetSkills.size();
        String summary = targetSkills.isEmpty()
                ? "This internship has no specific skill requirements listed."
                : "Your CV evidence covers %d of %d skills this internship is looking for.".formatted(matched.size(), targetSkills.size());

        return new InternshipFitResult(fitScore, matched, missing, summary);
    }

    private String toJson(InternshipFitResult result) {
        return objectMapper.writeValueAsString(result);
    }

    /** Used by roadmap.RoadmapService to re-read an already-computed fit analysis's missing
     *  skills without duplicating this class's JSON format knowledge. */
    public InternshipFitResult parseStored(InternshipFitAnalysis analysis) {
        return parse(analysis.getAnalysisJson());
    }

    private InternshipFitResult parse(String json) {
        return objectMapper.readValue(json, InternshipFitResult.class);
    }
}
