package com.internplatform.admin.companies;

import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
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
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminCompanyControllerTest {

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

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(
                        role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"),
                        role
                )
        );
    }

    private CompanyProfile createCompany(User user, ApprovalStatus status) {
        CompanyProfile profile = new CompanyProfile(user.getId());
        profile.setCompanyName("Nile Analytics " + UUID.randomUUID());
        profile.setIndustry("Software");
        profile.recordApprovalDecision(status, OffsetDateTime.now(ZoneOffset.UTC));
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
    void nonAdminCannotListCompanies() throws Exception {
        User company = createUser(Role.COMPANY);

        mockMvc.perform(get("/api/v1/admin/companies").with(asUser(company)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListsAllCompaniesRegardlessOfStatus() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile approved = createCompany(createUser(Role.COMPANY), ApprovalStatus.APPROVED);
        CompanyProfile pending = createCompany(createUser(Role.COMPANY), ApprovalStatus.PENDING);

        mockMvc.perform(get("/api/v1/admin/companies").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.companyProfileId=='" + approved.getId() + "')]").exists())
                .andExpect(jsonPath("$.content[?(@.companyProfileId=='" + pending.getId() + "')]").exists());
    }

    @Test
    void adminFiltersCompaniesByNameAndStatus() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile approved = createCompany(createUser(Role.COMPANY), ApprovalStatus.APPROVED);

        mockMvc.perform(get("/api/v1/admin/companies")
                        .queryParam("status", "APPROVED")
                        .queryParam("search", approved.getCompanyName().substring(0, 5))
                        .with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.companyProfileId=='" + approved.getId() + "')]").exists());
    }

    @Test
    void adminViewsCompanyDetailWithInternshipCount() throws Exception {
        User admin = createUser(Role.ADMIN);
        User companyUser = createUser(Role.COMPANY);
        CompanyProfile approved = createCompany(companyUser, ApprovalStatus.APPROVED);
        createInternship(approved.getId());

        mockMvc.perform(get("/api/v1/admin/companies/" + approved.getId()).with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(companyUser.getEmail()))
                .andExpect(jsonPath("$.internshipCount").value(1));
    }

    @Test
    void adminListsCompanysInternships() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile approved = createCompany(createUser(Role.COMPANY), ApprovalStatus.APPROVED);
        Internship internship = createInternship(approved.getId());

        mockMvc.perform(get("/api/v1/admin/companies/" + approved.getId() + "/internships").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + internship.getId() + "')]").exists());
    }

    @Test
    void adminSuspendsAndReactivatesApprovedCompany() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile approved = createCompany(createUser(Role.COMPANY), ApprovalStatus.APPROVED);

        mockMvc.perform(patch("/api/v1/admin/companies/" + approved.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "SUSPENDED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("SUSPENDED"));

        assertThat(companyProfileRepository.findById(approved.getId()).orElseThrow().getApprovalStatus())
                .isEqualTo(ApprovalStatus.SUSPENDED);

        mockMvc.perform(patch("/api/v1/admin/companies/" + approved.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "APPROVED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));
    }

    @Test
    void cannotSuspendAPendingCompany() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile pending = createCompany(createUser(Role.COMPANY), ApprovalStatus.PENDING);

        mockMvc.perform(patch("/api/v1/admin/companies/" + pending.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "SUSPENDED"))))
                .andExpect(status().isConflict());

        assertThat(companyProfileRepository.findById(pending.getId()).orElseThrow().getApprovalStatus())
                .isEqualTo(ApprovalStatus.PENDING);
    }

    @Test
    void invalidStatusTransitionValueRejected() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile approved = createCompany(createUser(Role.COMPANY), ApprovalStatus.APPROVED);

        mockMvc.perform(patch("/api/v1/admin/companies/" + approved.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "PENDING"))))
                .andExpect(status().isBadRequest());
    }

    private Internship createInternship(UUID companyProfileId) {
        Internship internship = new Internship(companyProfileId);
        internship.setTitle("Data Analyst Intern");
        internship.setDescription("Analyze things.");
        internship.setLocation("Cairo, Egypt");
        internship.setWorkMode(WorkMode.ONSITE);
        internship.setApplicationDeadline(LocalDate.now(ZoneOffset.UTC).plusDays(30));
        internship.setStatus(InternshipStatus.OPEN);
        internship.setApplicationMethod(ApplicationMethod.INTERNAL);
        return internshipRepository.saveAndFlush(internship);
    }
}
