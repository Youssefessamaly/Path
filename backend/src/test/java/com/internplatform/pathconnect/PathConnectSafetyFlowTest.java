package com.internplatform.pathconnect;

import com.internplatform.ats.access.AtsMemberRole;
import com.internplatform.ats.access.CompanyMember;
import com.internplatform.ats.access.CompanyMemberRepository;
import com.internplatform.ats.access.MemberStatus;
import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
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

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PathConnectSafetyFlowTest {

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
    private CompanyMemberRepository companyMemberRepository;

    @Autowired
    private PathConnectCompanySettingsRepository settingsRepository;

    @Autowired
    private PathConnectRepresentativeRepository representativeRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private PathConnectRequestRepository requestRepository;

    @Autowired
    private PathConnectBlockRepository blockRepository;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    private CompanyProfile createCompanyProfile(User owner, String name) {
        CompanyProfile profile = new CompanyProfile(owner.getId());
        profile.setCompanyName(name);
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

    private PathConnectRepresentative createActiveRepresentative(CompanyProfile profile, User repUser, User invitedBy) {
        settingsRepository.saveAndFlush(new PathConnectCompanySettings(profile.getId(), true, 50));
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative representative = new PathConnectRepresentative(
                profile.getId(), repUser.getId(), invitedBy.getId(), "Sara the Recruiter", "Talent Lead", "Happy to help.");
        representative.accept(OffsetDateTime.now(ZoneOffset.UTC));
        return representativeRepository.saveAndFlush(representative);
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

    @Test
    void studentCanReportARepresentative() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User repUser = createUser(Role.COMPANY);
        PathConnectRepresentative rep = createActiveRepresentative(profile, repUser, owner);
        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        mockMvc.perform(post("/api/v1/intern/path-connect/reports")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(),
                                "reason", "HARASSMENT", "details", "Inappropriate messages."))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.reason").value("HARASSMENT"));
    }

    @Test
    void blockingHidesRepresentativeFromOnlyThatStudentAndWithdrawsAPendingRequest() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User repUser = createUser(Role.COMPANY);
        PathConnectRepresentative rep = createActiveRepresentative(profile, repUser, owner);

        User internA = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, internA.getId());
        String createResponse = mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(internA)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(), "message", "Hi!"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String requestId = objectMapper.readTree(createResponse).get("id").asText();

        User internB = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, internB.getId());

        mockMvc.perform(post("/api/v1/intern/path-connect/blocks")
                        .with(asUser(internA)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString()))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/intern/path-connect/representatives").with(asUser(internA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/intern/path-connect/representatives").with(asUser(internB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        PathConnectRequest withdrawn = requestRepository.findById(UUID.fromString(requestId)).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(withdrawn.getStatus()).isEqualTo(RequestStatus.WITHDRAWN);
    }

    @Test
    void blockedStudentCannotCreateANewRequestButCanUnblockToRestoreAccess() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User repUser = createUser(Role.COMPANY);
        PathConnectRepresentative rep = createActiveRepresentative(profile, repUser, owner);

        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        mockMvc.perform(post("/api/v1/intern/path-connect/blocks")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString()))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(), "message", "Hi!"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/intern/path-connect/blocks").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].representativeId").value(rep.getId().toString()));

        mockMvc.perform(delete("/api/v1/intern/path-connect/blocks/" + rep.getId()).with(asUser(intern)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(), "message", "Hi!"))))
                .andExpect(status().isCreated());
    }
}
