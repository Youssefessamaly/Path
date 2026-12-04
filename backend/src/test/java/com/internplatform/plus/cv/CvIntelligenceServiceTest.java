package com.internplatform.plus.cv;

import com.internplatform.internprofile.EvidenceSource;
import com.internplatform.internprofile.EvidenceStrength;
import com.internplatform.internprofile.InternCvSkillEvidence;
import com.internplatform.internprofile.InternCvSkillEvidenceRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internprofile.SkillRepository;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class CvIntelligenceServiceTest {

    @Autowired
    private CvIntelligenceService cvIntelligenceService;

    @Autowired
    private CvAnalysisRepository analysisRepository;

    @Autowired
    private InternCvSkillEvidenceRepository evidenceRepository;

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID createInternProfile() {
        User user = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        InternProfile profile = new InternProfile(user.getId());
        return internProfileRepository.saveAndFlush(profile).getId();
    }

    @Test
    void emptyEvidenceProducesAnEmptyGroundedAnalysis() {
        UUID internProfileId = createInternProfile();

        CvAnalysisResult result = cvIntelligenceService.getOrGenerate(internProfileId);

        assertThat(result.strongSkills()).isEmpty();
        assertThat(result.areasToStrengthen()).isEmpty();
        assertThat(result.summary()).contains("No CV evidence found");
    }

    @Test
    void analysisGroupsSkillsByEvidenceStrengthAndNeverFabricatesASkill() {
        UUID internProfileId = createInternProfile();
        UUID strongSkillId = skillRepository.findAllByOrderByNameAsc().get(0).getId();
        UUID weakSkillId = skillRepository.findAllByOrderByNameAsc().get(1).getId();
        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, strongSkillId, EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, "Built a thing"));
        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, weakSkillId, EvidenceSource.SKILLS_LIST, EvidenceStrength.WEAK, null));

        CvAnalysisResult result = cvIntelligenceService.getOrGenerate(internProfileId);

        assertThat(result.strongSkills()).hasSize(1);
        assertThat(result.strongSkills().get(0).skillId()).isEqualTo(strongSkillId);
        assertThat(result.areasToStrengthen()).hasSize(1);
        assertThat(result.areasToStrengthen().get(0).skillId()).isEqualTo(weakSkillId);

        // Only ever the two evidenced skills ever appear — nothing fabricated.
        List<UUID> allSkillIds = List.of(strongSkillId, weakSkillId);
        assertThat(result.strongSkills()).allMatch(insight -> allSkillIds.contains(insight.skillId()));
        assertThat(result.areasToStrengthen()).allMatch(insight -> allSkillIds.contains(insight.skillId()));
    }

    @Test
    void repeatedCallsWithUnchangedEvidenceDoNotCreateANewAnalysisRow() {
        UUID internProfileId = createInternProfile();
        UUID skillId = skillRepository.findAllByOrderByNameAsc().get(0).getId();
        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, skillId, EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, "Built a thing"));

        cvIntelligenceService.getOrGenerate(internProfileId);
        cvIntelligenceService.getOrGenerate(internProfileId);

        assertThat(analysisRepository.findFirstByInternProfileIdOrderByCreatedAtDesc(internProfileId)).isPresent();
        long rowCount = analysisRepository.findAll().stream()
                .filter(a -> a.getInternProfileId().equals(internProfileId))
                .count();
        assertThat(rowCount).isEqualTo(1);
    }

    @Test
    void changedEvidenceProducesANewAnalysisRow() {
        UUID internProfileId = createInternProfile();
        UUID skillId = skillRepository.findAllByOrderByNameAsc().get(0).getId();
        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, skillId, EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, "Built a thing"));
        cvIntelligenceService.getOrGenerate(internProfileId);

        UUID secondSkillId = skillRepository.findAllByOrderByNameAsc().get(1).getId();
        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, secondSkillId, EvidenceSource.CERTIFICATION, EvidenceStrength.MODERATE, null));
        cvIntelligenceService.getOrGenerate(internProfileId);

        long rowCount = analysisRepository.findAll().stream()
                .filter(a -> a.getInternProfileId().equals(internProfileId))
                .count();
        assertThat(rowCount).isEqualTo(2);
    }
}
