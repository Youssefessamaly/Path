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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PathConnectRequestFlowTest {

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

    private void enableConnect(CompanyProfile profile) {
        settingsRepository.saveAndFlush(new PathConnectCompanySettings(profile.getId(), true, 50));
    }

    private PathConnectRepresentative createActiveRepresentative(CompanyProfile profile, User repUser, User invitedBy) {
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

    /** PATH Plus invariant (corrected): PATH Connect — including just browsing the directory —
     *  is a premium feature, not only submitting a request. A free student gets a static
     *  preview/upgrade prompt client-side; the API itself 402s. */
    @Test
    void directoryRequiresAnActivePlusSubscription() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        enableConnect(profile);
        User repUser = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        createActiveRepresentative(profile, repUser, owner);

        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/intern/path-connect/representatives").with(asUser(intern)))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void plusInternCanBrowseTheDirectory() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        enableConnect(profile);
        User repUser = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        createActiveRepresentative(profile, repUser, owner);

        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        mockMvc.perform(get("/api/v1/intern/path-connect/representatives").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].companyName").value("Pathora Technologies"))
                .andExpect(jsonPath("$[0].displayName").value("Sara the Recruiter"));
    }

    @Test
    void nonPlusInternCannotSubmitARequest() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        enableConnect(profile);
        User repUser = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative rep = createActiveRepresentative(profile, repUser, owner);

        User intern = createUser(Role.INTERN);

        mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(), "message", "Hi there!"))))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void plusInternCanCreateListAndWithdrawARequest() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        enableConnect(profile);
        User repUser = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative rep = createActiveRepresentative(profile, repUser, owner);

        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        String createResponse = mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(), "message", "Hi there!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.companyName").value("Pathora Technologies"))
                .andReturn().getResponse().getContentAsString();
        String requestId = objectMapper.readTree(createResponse).get("id").asText();

        mockMvc.perform(get("/api/v1/intern/path-connect/requests").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(requestId));

        mockMvc.perform(patch("/api/v1/intern/path-connect/requests/" + requestId + "/withdraw").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));

        mockMvc.perform(patch("/api/v1/intern/path-connect/requests/" + requestId + "/withdraw").with(asUser(intern)))
                .andExpect(status().isConflict());
    }

    @Test
    void representativeInboxIsIsolatedFromAnotherRepresentativeAtTheSameCompany() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        enableConnect(profile);

        User repUserA = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUserA.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative repA = createActiveRepresentative(profile, repUserA, owner);

        User repUserB = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUserB.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        createActiveRepresentative(profile, repUserB, owner);

        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());
        mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", repA.getId().toString(), "message", "Hi Rep A!"))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/company/path-connect/requests").with(asUser(repUserA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/company/path-connect/requests").with(asUser(repUserB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void representativeCanAcceptARequestButNotRespondTwice() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        enableConnect(profile);
        User repUser = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative rep = createActiveRepresentative(profile, repUser, owner);

        User intern = createUser(Role.INTERN);
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());
        String createResponse = mockMvc.perform(post("/api/v1/intern/path-connect/requests")
                        .with(asUser(intern)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("representativeId", rep.getId().toString(), "message", "Hi there!"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String requestId = objectMapper.readTree(createResponse).get("id").asText();

        mockMvc.perform(patch("/api/v1/company/path-connect/requests/" + requestId + "/respond")
                        .with(asUser(repUser)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "ACCEPTED", "responseMessage", "Happy to chat!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(patch("/api/v1/company/path-connect/requests/" + requestId + "/respond")
                        .with(asUser(repUser)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "DECLINED"))))
                .andExpect(status().isConflict());
    }

    @Test
    void nonRepresentativeCompanyUserCannotAccessInbox() throws Exception {
        User owner = createUser(Role.COMPANY);
        createCompanyProfile(owner, "Pathora Technologies");

        mockMvc.perform(get("/api/v1/company/path-connect/requests").with(asUser(owner)))
                .andExpect(status().isNotFound());
    }
}
