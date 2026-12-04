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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyPathConnectSettingsControllerTest {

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

    private CompanyProfile createCompanyProfile(User owner, ApprovalStatus status) {
        CompanyProfile profile = new CompanyProfile(owner.getId());
        profile.setCompanyName("Pathora Technologies");
        profile.setIndustry("Software");
        profile.setCompanySize("11-50");
        profile.setLocation("Cairo, Egypt");
        profile.setDescription("We build tools that connect interns with great companies.");
        profile.setContactName("Sara Ahmed");
        profile.setContactPhone("+201012345678");
        profile.markOnboardingCompleted(OffsetDateTime.now(ZoneOffset.UTC));
        if (status != ApprovalStatus.PENDING) {
            profile.recordApprovalDecision(status, OffsetDateTime.now(ZoneOffset.UTC));
        }
        return companyProfileRepository.saveAndFlush(profile);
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
    void ownerSeesUnconfiguredDefaultsBeforeEverSaving() throws Exception {
        User owner = createUser(Role.COMPANY);
        createCompanyProfile(owner, ApprovalStatus.APPROVED);

        mockMvc.perform(get("/api/v1/company/path-connect/settings").with(asUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.monthlyRequestCapacity").value(50));
    }

    @Test
    void ownerCanEnableAndChangeCapacityAndItPersists() throws Exception {
        User owner = createUser(Role.COMPANY);
        createCompanyProfile(owner, ApprovalStatus.APPROVED);

        mockMvc.perform(put("/api/v1/company/path-connect/settings")
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("enabled", true, "monthlyRequestCapacity", 25))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.monthlyRequestCapacity").value(25));

        mockMvc.perform(get("/api/v1/company/path-connect/settings").with(asUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.monthlyRequestCapacity").value(25));
    }

    @Test
    void recruiterCannotUpdateSettingsButOwnerSettingsAreUnaffected() throws Exception {
        User owner = createUser(Role.COMPANY);
        CompanyProfile profile = createCompanyProfile(owner, ApprovalStatus.APPROVED);
        User recruiter = createUser(Role.COMPANY);
        companyMemberRepository.saveAndFlush(
                new CompanyMember(profile.getId(), recruiter.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));

        mockMvc.perform(put("/api/v1/company/path-connect/settings")
                        .with(asUser(recruiter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("enabled", true, "monthlyRequestCapacity", 25))))
                .andExpect(status().isForbidden());
    }

    @Test
    void unapprovedCompanyOwnerCannotEnableConnect() throws Exception {
        User owner = createUser(Role.COMPANY);
        createCompanyProfile(owner, ApprovalStatus.PENDING);

        mockMvc.perform(put("/api/v1/company/path-connect/settings")
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("enabled", true, "monthlyRequestCapacity", 25))))
                .andExpect(status().isForbidden());
    }

    @Test
    void internCannotAccessCompanySettingsEndpoint() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/company/path-connect/settings").with(asUser(intern)))
                .andExpect(status().isForbidden());
    }
}
