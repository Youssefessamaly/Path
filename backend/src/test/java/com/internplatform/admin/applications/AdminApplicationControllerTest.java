package com.internplatform.admin.applications;

import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internship.ApplicationMethod;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internship.InternshipStatus;
import com.internplatform.internship.WorkMode;
import com.internplatform.internshipapplication.ApplicationStatus;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminApplicationControllerTest {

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

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private InternshipApplicationRepository applicationRepository;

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

    private InternshipApplication createApplication(Internship internship) {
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
        return applicationRepository.saveAndFlush(application);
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
    void nonAdminCannotListApplications() throws Exception {
        mockMvc.perform(get("/api/v1/admin/applications").with(asUser(createUser(Role.COMPANY))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListsAndFiltersApplicationsByInternshipAndStatus() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile company = createCompany(createUser(Role.COMPANY));
        Internship internship = createInternship(company.getId());
        InternshipApplication application = createApplication(internship);

        mockMvc.perform(get("/api/v1/admin/applications")
                        .queryParam("internshipId", internship.getId().toString())
                        .with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + application.getId() + "')]").exists())
                .andExpect(jsonPath("$.content[0].applicantName").value("Amina Hassan"));

        mockMvc.perform(get("/api/v1/admin/applications")
                        .queryParam("status", "ACCEPTED")
                        .queryParam("internshipId", internship.getId().toString())
                        .with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + application.getId() + "')]").doesNotExist());
    }

    @Test
    void adminViewsApplicationDetailWithoutCvContent() throws Exception {
        User admin = createUser(Role.ADMIN);
        CompanyProfile company = createCompany(createUser(Role.COMPANY));
        Internship internship = createInternship(company.getId());
        InternshipApplication application = createApplication(internship);

        mockMvc.perform(get("/api/v1/admin/applications/" + application.getId()).with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicantName").value("Amina Hassan"))
                .andExpect(jsonPath("$.companyName").value(company.getCompanyName()))
                .andExpect(jsonPath("$.cvFileName").value("resume.pdf"))
                .andExpect(jsonPath("$.status").value("APPLIED"));
    }

    @Test
    void unknownApplicationReturns404() throws Exception {
        mockMvc.perform(get("/api/v1/admin/applications/" + UUID.randomUUID()).with(asUser(createUser(Role.ADMIN))))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidStatusFilterRejected() throws Exception {
        mockMvc.perform(get("/api/v1/admin/applications").queryParam("status", "NOPE").with(asUser(createUser(Role.ADMIN))))
                .andExpect(status().isBadRequest());
    }
}
