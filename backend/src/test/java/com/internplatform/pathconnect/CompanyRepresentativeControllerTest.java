package com.internplatform.pathconnect;

import com.internplatform.ats.access.AtsMemberRole;
import com.internplatform.ats.access.CompanyMember;
import com.internplatform.ats.access.CompanyMemberRepository;
import com.internplatform.ats.access.MemberStatus;
import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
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
class CompanyRepresentativeControllerTest {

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

    private CompanyMember addMember(CompanyProfile profile, User user, AtsMemberRole role) {
        return companyMemberRepository.saveAndFlush(
                new CompanyMember(profile.getId(), user.getId(), role, MemberStatus.ACTIVE));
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

    private Map<String, Object> inviteBody(String email) {
        return Map.of("email", email, "displayName", "Sara the Recruiter", "title", "Talent Lead", "bio", "Happy to help.");
    }

    @Test
    void ownerInvitesAnActiveMemberAndTheyCanAcceptIt() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User recruiter = createUser(Role.COMPANY);
        addMember(profile, recruiter, AtsMemberRole.RECRUITER);

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(recruiter.getEmail()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INVITED"));

        mockMvc.perform(get("/api/v1/company/path-connect/representatives/me").with(asUser(recruiter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INVITED"));

        mockMvc.perform(patch("/api/v1/company/path-connect/representatives/me/accept").with(asUser(recruiter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/company/path-connect/representatives").with(asUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void inviteeCanDeclineAndCannotAcceptAfterDeclining() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User recruiter = createUser(Role.COMPANY);
        addMember(profile, recruiter, AtsMemberRole.RECRUITER);

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(recruiter.getEmail()))))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/v1/company/path-connect/representatives/me/decline").with(asUser(recruiter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));

        mockMvc.perform(patch("/api/v1/company/path-connect/representatives/me/accept").with(asUser(recruiter)))
                .andExpect(status().isConflict());
    }

    @Test
    void cannotInviteAUserWhoBelongsToADifferentCompany() throws Exception {
        User ownerA = createUser(Role.COMPANY);
        createCompanyProfile(ownerA, "Company A");
        User ownerB = createUser(Role.COMPANY);
        createCompanyProfile(ownerB, "Company B");

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(ownerA)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(ownerB.getEmail()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cannotInviteAnInternAccount() throws Exception {
        User owner = createUser(Role.COMPANY);
        createCompanyProfile(owner, "Pathora Technologies");
        User intern = createUser(Role.INTERN);

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(intern.getEmail()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cannotInviteAnUnknownEmail() throws Exception {
        User owner = createUser(Role.COMPANY);
        createCompanyProfile(owner, "Pathora Technologies");

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(inviteBody("nobody-" + UUID.randomUUID() + "@example.test"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotReinviteSomeoneAlreadyActiveOrInvited() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User recruiter = createUser(Role.COMPANY);
        addMember(profile, recruiter, AtsMemberRole.RECRUITER);

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(recruiter.getEmail()))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(recruiter.getEmail()))))
                .andExpect(status().isConflict());
    }

    @Test
    void recruiterCannotInviteOrRevoke() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User recruiter = createUser(Role.COMPANY);
        addMember(profile, recruiter, AtsMemberRole.RECRUITER);

        mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(recruiter)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(recruiter.getEmail()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanRevokeAnActiveRepresentativeAndOwnerBCannotTouchIt() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, "Pathora Technologies");
        User recruiter = createUser(Role.COMPANY);
        addMember(profile, recruiter, AtsMemberRole.RECRUITER);

        String createResponse = mockMvc.perform(post("/api/v1/company/path-connect/representatives")
                        .with(asUser(owner)).contentType(MediaType.APPLICATION_JSON).content(toJson(inviteBody(recruiter.getEmail()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String representativeId = objectMapper.readTree(createResponse).get("id").asText();

        mockMvc.perform(patch("/api/v1/company/path-connect/representatives/me/accept").with(asUser(recruiter)))
                .andExpect(status().isOk());

        User ownerB = createUser(Role.COMPANY);
        createCompanyProfile(ownerB, "Company B");
        mockMvc.perform(patch("/api/v1/company/path-connect/representatives/" + representativeId + "/revoke")
                        .with(asUser(ownerB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/company/path-connect/representatives/" + representativeId + "/revoke")
                        .with(asUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));
    }
}
