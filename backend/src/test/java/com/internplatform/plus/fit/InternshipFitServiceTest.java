package com.internplatform.plus.fit;

import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internprofile.EvidenceSource;
import com.internplatform.internprofile.EvidenceStrength;
import com.internplatform.internprofile.InternCvSkillEvidence;
import com.internplatform.internprofile.InternCvSkillEvidenceRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internprofile.Skill;
import com.internplatform.internprofile.SkillRepository;
import com.internplatform.internship.ApplicationMethod;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internship.WorkMode;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class InternshipFitServiceTest {

    @Autowired
    private InternshipFitService fitService;

    @Autowired
    private InternshipFitRepository fitRepository;

    @Autowired
    private InternshipRepository internshipRepository;

    @Autowired
    private CompanyProfileRepository companyProfileRepository;

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private InternCvSkillEvidenceRepository evidenceRepository;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID createInternProfile() {
        User user = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        return internProfileRepository.saveAndFlush(new InternProfile(user.getId())).getId();
    }

    private Internship createInternship(List<Skill> targetSkills) {
        User owner = userRepository.saveAndFlush(
                new User("company-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.COMPANY));
        CompanyProfile profile = new CompanyProfile(owner.getId());
        profile.setCompanyName("Pathora Technologies");
        profile.markOnboardingCompleted(OffsetDateTime.now(ZoneOffset.UTC));
        profile.recordApprovalDecision(ApprovalStatus.APPROVED, OffsetDateTime.now(ZoneOffset.UTC));
        CompanyProfile savedProfile = companyProfileRepository.saveAndFlush(profile);

        Internship internship = new Internship(savedProfile.getId());
        internship.setTitle("Backend Engineering Intern");
        internship.setDescription("Work on our core platform.");
        internship.setLocation("Cairo, Egypt");
        internship.setWorkMode(WorkMode.HYBRID);
        internship.setApplicationDeadline(LocalDate.now(ZoneOffset.UTC).plusDays(30));
        internship.setStatus(InternshipStatus.OPEN);
        internship.setSkills(new java.util.HashSet<>(targetSkills));
        internship.setTargetMajors(Set.of());
        internship.setApplicationMethod(ApplicationMethod.INTERNAL);
        return internshipRepository.saveAndFlush(internship);
    }

    @Test
    void fitScoreReflectsOnlyPublicTargetSkillsAgainstTheInternsOwnEvidence() {
        List<Skill> allSkills = skillRepository.findAllByOrderByNameAsc();
        Skill matchedSkill = allSkills.get(0);
        Skill missingSkill = allSkills.get(1);
        Internship internship = createInternship(List.of(matchedSkill, missingSkill));

        UUID internProfileId = createInternProfile();
        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, matchedSkill.getId(), EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, null));

        InternshipFitResult result = fitService.getOrGenerate(internProfileId, internship.getId());

        assertThat(result.fitScore()).isEqualTo(50);
        assertThat(result.matchedSkills()).extracting(MatchedSkill::skillId).containsExactly(matchedSkill.getId());
        assertThat(result.missingSkills()).extracting(MatchedSkill::skillId).containsExactly(missingSkill.getId());
    }

    @Test
    void cachedResultIsReusedUntilEvidenceChanges() {
        List<Skill> allSkills = skillRepository.findAllByOrderByNameAsc();
        Internship internship = createInternship(List.of(allSkills.get(0)));
        UUID internProfileId = createInternProfile();

        fitService.getOrGenerate(internProfileId, internship.getId());
        fitService.getOrGenerate(internProfileId, internship.getId());

        long rowCount = fitRepository.findAll().stream()
                .filter(a -> a.getInternProfileId().equals(internProfileId))
                .count();
        assertThat(rowCount).isEqualTo(1);

        evidenceRepository.save(new InternCvSkillEvidence(
                internProfileId, allSkills.get(0).getId(), EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, null));
        InternshipFitResult updated = fitService.getOrGenerate(internProfileId, internship.getId());

        assertThat(updated.fitScore()).isEqualTo(100);
        rowCount = fitRepository.findAll().stream()
                .filter(a -> a.getInternProfileId().equals(internProfileId))
                .count();
        assertThat(rowCount).isEqualTo(1); // same row, updated in place — not accumulated
    }
}
