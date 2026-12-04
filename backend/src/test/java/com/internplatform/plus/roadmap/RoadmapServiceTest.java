package com.internplatform.plus.roadmap;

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
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import com.internplatform.interviewfeedback.CandidateFeedback;
import com.internplatform.interviewfeedback.CandidateFeedbackRepository;
import com.internplatform.interviewfeedback.FeedbackStatus;
import com.internplatform.interviewfeedback.InterviewSession;
import com.internplatform.interviewfeedback.InterviewSessionRepository;
import com.internplatform.plus.fit.InternshipFitService;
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
class RoadmapServiceTest {

    @Autowired
    private RoadmapService roadmapService;

    @Autowired
    private RoadmapItemRepository roadmapItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private InternCvSkillEvidenceRepository evidenceRepository;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private CompanyProfileRepository companyProfileRepository;

    @Autowired
    private InternshipRepository internshipRepository;

    @Autowired
    private InternshipApplicationRepository applicationRepository;

    @Autowired
    private InterviewSessionRepository sessionRepository;

    @Autowired
    private CandidateFeedbackRepository candidateFeedbackRepository;

    @Autowired
    private InternshipFitService fitService;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    @Test
    void refreshAggregatesCvGapInterviewFeedbackAndInternshipFitItems() {
        // --- intern + CV gap ---
        User internUser = createUser(Role.INTERN);
        InternProfile profile = internProfileRepository.saveAndFlush(new InternProfile(internUser.getId()));
        List<Skill> skills = skillRepository.findAllByOrderByNameAsc();
        Skill weakSkill = skills.get(0);
        Skill missingFitSkill = skills.get(1);
        evidenceRepository.save(new InternCvSkillEvidence(
                profile.getId(), weakSkill.getId(), EvidenceSource.SKILLS_LIST, EvidenceStrength.WEAK, null));

        // --- company + internship + application + published feedback with growth areas ---
        User owner = createUser(Role.COMPANY);
        CompanyProfile companyProfile = new CompanyProfile(owner.getId());
        companyProfile.setCompanyName("Pathora Technologies");
        companyProfile.markOnboardingCompleted(OffsetDateTime.now(ZoneOffset.UTC));
        companyProfile.recordApprovalDecision(ApprovalStatus.APPROVED, OffsetDateTime.now(ZoneOffset.UTC));
        CompanyProfile savedCompanyProfile = companyProfileRepository.saveAndFlush(companyProfile);

        Internship internship = new Internship(savedCompanyProfile.getId());
        internship.setTitle("Backend Engineering Intern");
        internship.setDescription("Work on our core platform.");
        internship.setLocation("Cairo, Egypt");
        internship.setWorkMode(WorkMode.HYBRID);
        internship.setApplicationDeadline(LocalDate.now(ZoneOffset.UTC).plusDays(30));
        internship.setStatus(InternshipStatus.OPEN);
        internship.setSkills(Set.of(missingFitSkill));
        internship.setTargetMajors(Set.of());
        internship.setApplicationMethod(ApplicationMethod.INTERNAL);
        Internship savedInternship = internshipRepository.saveAndFlush(internship);

        InternshipApplication application = new InternshipApplication(savedInternship.getId(), profile.getId());
        application.setCvFileName("resume.pdf");
        application.setCvStorageKey(UUID.randomUUID() + "/resume.pdf");
        application.setCvContentType("application/pdf");
        application.setCvSizeBytes(1024);
        application.setCvUploadedAt(OffsetDateTime.now(ZoneOffset.UTC));
        InternshipApplication savedApplication = applicationRepository.saveAndFlush(application);

        InterviewSession session = new InterviewSession(
                savedApplication.getId(), savedCompanyProfile.getId(), null, null,
                OffsetDateTime.now(ZoneOffset.UTC), owner.getId());
        InterviewSession savedSession = sessionRepository.saveAndFlush(session);

        CandidateFeedback feedback = new CandidateFeedback(savedSession.getId());
        feedback.editBeforePublish("Great communicator", "Practice system design basics", "Solid overall.");
        feedback.submitForApproval();
        feedback.approve(owner.getId(), OffsetDateTime.now(ZoneOffset.UTC));
        feedback.publish(OffsetDateTime.now(ZoneOffset.UTC));
        candidateFeedbackRepository.saveAndFlush(feedback);

        // --- compute a fit analysis so an INTERNSHIP_FIT gap exists ---
        fitService.getOrGenerate(profile.getId(), savedInternship.getId());

        List<RoadmapItemResponse> items = roadmapService.refreshAndList(internUser.getId());

        assertThat(items).anySatisfy(item -> {
            assertThat(item.sourceType()).isEqualTo(RoadmapSourceType.CV_GAP);
            assertThat(item.skillId()).isEqualTo(weakSkill.getId());
        });
        assertThat(items).anySatisfy(item -> {
            assertThat(item.sourceType()).isEqualTo(RoadmapSourceType.INTERVIEW_FEEDBACK);
            assertThat(item.description()).isEqualTo("Practice system design basics");
        });
        assertThat(items).anySatisfy(item -> {
            assertThat(item.sourceType()).isEqualTo(RoadmapSourceType.INTERNSHIP_FIT);
            assertThat(item.skillId()).isEqualTo(missingFitSkill.getId());
        });
    }

    @Test
    void refreshNeverResetsAStatusTheStudentAlreadySet() {
        User internUser = createUser(Role.INTERN);
        InternProfile profile = internProfileRepository.saveAndFlush(new InternProfile(internUser.getId()));
        Skill weakSkill = skillRepository.findAllByOrderByNameAsc().get(0);
        evidenceRepository.save(new InternCvSkillEvidence(
                profile.getId(), weakSkill.getId(), EvidenceSource.SKILLS_LIST, EvidenceStrength.WEAK, null));

        List<RoadmapItemResponse> firstPass = roadmapService.refreshAndList(internUser.getId());
        UUID itemId = firstPass.get(0).id();
        roadmapService.updateStatus(internUser.getId(), itemId, RoadmapItemStatus.IN_PROGRESS);

        List<RoadmapItemResponse> secondPass = roadmapService.refreshAndList(internUser.getId());

        assertThat(secondPass).filteredOn(item -> item.id().equals(itemId))
                .singleElement()
                .satisfies(item -> assertThat(item.status()).isEqualTo(RoadmapItemStatus.IN_PROGRESS));
        // Still exactly one CV_GAP item for this skill — refresh didn't duplicate it either.
        long matchingRows = roadmapItemRepository.findAllByInternProfileIdOrderByCreatedAtDesc(profile.getId()).stream()
                .filter(item -> item.getSkillId() != null && item.getSkillId().equals(weakSkill.getId())
                        && item.getSourceType() == RoadmapSourceType.CV_GAP)
                .count();
        assertThat(matchingRows).isEqualTo(1);
    }
}
