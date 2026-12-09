package com.internplatform.interviewfeedback;

import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internprofile.SkillRepository;
import com.internplatform.internship.ApplicationMethod;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internship.WorkMode;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import com.internplatform.subscription.SubscriptionTestFixtures;
import com.internplatform.subscription.UserSubscriptionRepository;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The decisive test for the whole Interview Feedback phase: internal notes must never appear
 *  anywhere in what an intern can see, at any point in the lifecycle — not as a structured
 *  field, and not even as a raw substring of the response body. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InternInterviewFeedbackControllerTest {

    private static final String SECRET_INTERNAL_NOTE =
            "CONFIDENTIAL: candidate seemed nervous, salary expectations too high, do not proceed.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CompanyProfileRepository companyProfileRepository;

    @Autowired
    private InternshipRepository internshipRepository;

    @Autowired
    private InternshipApplicationRepository applicationRepository;

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private UserSubscriptionRepository userSubscriptionRepository;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    private CompanyProfile createCompanyProfile(User owner) {
        CompanyProfile profile = new CompanyProfile(owner.getId());
        profile.setCompanyName("Pathora Technologies");
        profile.setIndustry("Software");
        profile.setCompanySize("11-50");
        profile.setLocation("Cairo, Egypt");
        profile.setDescription("We build tools that connect interns with great companies.");
        profile.setContactName("Sara Ahmed");
        profile.setContactPhone("+201012345678");
        profile.markOnboardingCompleted(OffsetDateTime.now(ZoneOffset.UTC));
        profile.recordApprovalDecision(ApprovalStatus.APPROVED, OffsetDateTime.now(ZoneOffset.UTC));
        return companyProfileRepository.saveAndFlush(profile);
    }

    private Internship createInternship(CompanyProfile owner) {
        Internship internship = new Internship(owner.getId());
        internship.setTitle("Backend Engineering Intern");
        internship.setDescription("Work on our core platform.");
        internship.setLocation("Cairo, Egypt");
        internship.setWorkMode(WorkMode.HYBRID);
        internship.setApplicationDeadline(LocalDate.now(ZoneOffset.UTC).plusDays(30));
        internship.setStatus(InternshipStatus.OPEN);
        internship.setSkills(Set.of(skillRepository.findAllByOrderByNameAsc().get(0)));
        internship.setTargetMajors(Set.of());
        internship.setApplicationMethod(ApplicationMethod.INTERNAL);
        return internshipRepository.saveAndFlush(internship);
    }

    private record ApplicationFixture(InternshipApplication application, User internUser) {
    }

    private ApplicationFixture createApplication(Internship internship) {
        User internUser = createUser(Role.INTERN);
        InternProfile profile = new InternProfile(internUser.getId());
        profile.setFirstName("Amina");
        profile.setLastName("Hassan");
        InternProfile savedProfile = internProfileRepository.saveAndFlush(profile);

        InternshipApplication application = new InternshipApplication(internship.getId(), savedProfile.getId());
        application.setCvFileName("resume.pdf");
        application.setCvStorageKey(UUID.randomUUID() + "/resume.pdf");
        application.setCvContentType("application/pdf");
        application.setCvSizeBytes(1024);
        application.setCvUploadedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return new ApplicationFixture(applicationRepository.saveAndFlush(application), internUser);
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

    private String toJson(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    private String createSession(User owner, UUID applicationId) throws Exception {
        String response = mockMvc.perform(post("/api/v1/company/applications/" + applicationId + "/interview-sessions")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("scheduledAt", OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).toString()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asText();
    }

    @Test
    void publishedFeedbackIsVisibleButInternalNotesNeverAppearAnywhereInTheResponse() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner);
        Internship internship = createInternship(profile);
        ApplicationFixture fixture = createApplication(internship);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(userSubscriptionRepository, fixture.internUser().getId());
        String sessionId = createSession(owner, fixture.application().getId());

        mockMvc.perform(put("/api/v1/company/interview-sessions/" + sessionId + "/assessment")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("overallRating", "NO", "internalNotes", SECRET_INTERNAL_NOTE))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("strengths", "Great communicator",
                                "growthAreas", "System design", "summary", "Solid candidate overall."))))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/submit").with(asUser(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/approve").with(asUser(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/publish").with(asUser(owner)))
                .andExpect(status().isOk());

        String internResponse = mockMvc.perform(get("/api/v1/intern/applications/" + fixture.application().getId() + "/interview-feedback")
                        .with(asUser(fixture.internUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].strengths").value("Great communicator"))
                .andReturn().getResponse().getContentAsString();

        assertThat(internResponse).doesNotContain(SECRET_INTERNAL_NOTE);
        assertThat(internResponse).doesNotContainIgnoringCase("internalNotes");
        assertThat(internResponse).doesNotContainIgnoringCase("overallRating");
        assertThat(internResponse).doesNotContainIgnoringCase("structuredScores");
    }

    @Test
    void unpublishedFeedbackIsInvisibleToTheIntern() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner);
        Internship internship = createInternship(profile);
        ApplicationFixture fixture = createApplication(internship);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(userSubscriptionRepository, fixture.internUser().getId());
        String sessionId = createSession(owner, fixture.application().getId());

        mockMvc.perform(put("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("strengths", "Not yet published"))))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/submit").with(asUser(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/approve").with(asUser(owner)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/intern/applications/" + fixture.application().getId() + "/interview-feedback")
                        .with(asUser(fixture.internUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anotherInternCannotViewSomeoneElsesApplicationFeedback() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner);
        Internship internship = createInternship(profile);
        ApplicationFixture fixture = createApplication(internship);

        User otherIntern = createUser(Role.INTERN);
        // Grants Plus to the OTHER intern specifically, so a 404 here proves the ownership
        // check still runs (and runs correctly) rather than just reflecting a 402 every
        // non-subscriber would get regardless of whose application they asked for.
        SubscriptionTestFixtures.grantActiveSandboxSubscription(userSubscriptionRepository, otherIntern.getId());

        mockMvc.perform(get("/api/v1/intern/applications/" + fixture.application().getId() + "/interview-feedback")
                        .with(asUser(otherIntern)))
                .andExpect(status().isNotFound());
    }

    /** PATH Plus invariant: detailed interview feedback is a premium feature — a non-Plus
     *  intern is blocked before any application/ownership lookup even happens. */
    @Test
    void nonPlusInternCannotViewPublishedFeedback() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner);
        Internship internship = createInternship(profile);
        ApplicationFixture fixture = createApplication(internship);
        String sessionId = createSession(owner, fixture.application().getId());

        mockMvc.perform(put("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("strengths", "Great communicator"))))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/submit").with(asUser(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/approve").with(asUser(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/company/interview-sessions/" + sessionId + "/candidate-feedback/publish").with(asUser(owner)))
                .andExpect(status().isOk());

        // fixture.internUser() deliberately never granted a subscription in this test.
        mockMvc.perform(get("/api/v1/intern/applications/" + fixture.application().getId() + "/interview-feedback")
                        .with(asUser(fixture.internUser())))
                .andExpect(status().isPaymentRequired());
    }
}
