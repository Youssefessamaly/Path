package com.internplatform.admin.internships;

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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
class AdminInternshipControllerTest {

    @Autowired
    private MockMvc mockMvc;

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
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    private CompanyProfile createCompany(User user) {
        CompanyProfile profile = new CompanyProfile(user.getId());
        profile.setCompanyName("Nile Analytics " + UUID.randomUUID());
        profile.recordApprovalDecision(ApprovalStatus.APPROVED, OffsetDateTime.now(ZoneOffset.UTC));
        return companyProfileRepository.saveAndFlush(profile);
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

    private RequestPostProcessor asUser(User user) {
        Consumer<Jwt.Builder> claims = builder -> builder
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name());
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(claims)
                .authorities(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    @Test
    void nonAdminCannotListInternships() throws Exception {
        mockMvc.perform(get("/api/v1/admin/internships").with(asUser(createUser(Role.INTERN))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListsAndFiltersInternships() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile company = createCompany(createUser(Role.COMPANY));
        Internship internship = createInternship(company.getId());

        mockMvc.perform(get("/api/v1/admin/internships")
                        .queryParam("companyProfileId", company.getId().toString())
                        .with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + internship.getId() + "')]").exists());

        mockMvc.perform(get("/api/v1/admin/internships")
                        .queryParam("status", "CLOSED")
                        .queryParam("companyProfileId", company.getId().toString())
                        .with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + internship.getId() + "')]").doesNotExist());
    }

    @Test
    void adminViewsInternshipDetail() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile company = createCompany(createUser(Role.COMPANY));
        Internship internship = createInternship(company.getId());

        mockMvc.perform(get("/api/v1/admin/internships/" + internship.getId()).with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Data Analyst Intern"))
                .andExpect(jsonPath("$.companyName").value(company.getCompanyName()))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void unknownInternshipReturns404() throws Exception {
        mockMvc.perform(get("/api/v1/admin/internships/" + UUID.randomUUID()).with(asUser(createUser(Role.ADMIN))))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminClosesInternship() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile company = createCompany(createUser(Role.COMPANY));
        Internship internship = createInternship(company.getId());

        mockMvc.perform(patch("/api/v1/admin/internships/" + internship.getId() + "/close").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        assertThat(internshipRepository.findById(internship.getId()).orElseThrow().getStatus())
                .isEqualTo(InternshipStatus.CLOSED);

        // Idempotent — closing an already-CLOSED internship is a silent no-op, not an error.
        mockMvc.perform(patch("/api/v1/admin/internships/" + internship.getId() + "/close").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }
}
