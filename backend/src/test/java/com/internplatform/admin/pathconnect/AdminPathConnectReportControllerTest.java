package com.internplatform.admin.pathconnect;

import com.internplatform.admin.audit.AdminAuditLogRepository;
import com.internplatform.ats.access.AtsMemberRole;
import com.internplatform.ats.access.CompanyMember;
import com.internplatform.ats.access.CompanyMemberRepository;
import com.internplatform.ats.access.MemberStatus;
import com.internplatform.companyprofile.ApprovalStatus;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.pathconnect.PathConnectCompanySettings;
import com.internplatform.pathconnect.PathConnectCompanySettingsRepository;
import com.internplatform.pathconnect.PathConnectReport;
import com.internplatform.pathconnect.PathConnectReportRepository;
import com.internplatform.pathconnect.PathConnectRepresentative;
import com.internplatform.pathconnect.PathConnectRepresentativeRepository;
import com.internplatform.pathconnect.ReportReason;
import com.internplatform.pathconnect.RepresentativeStatus;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminPathConnectReportControllerTest {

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
    private PathConnectReportRepository reportRepository;

    @Autowired
    private AdminAuditLogRepository auditLogRepository;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
    }

    private PathConnectRepresentative createActiveRepresentative(User owner, User repUser) {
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
        companyProfileRepository.saveAndFlush(profile);
        settingsRepository.saveAndFlush(new PathConnectCompanySettings(profile.getId(), true, 50));
        companyMemberRepository.saveAndFlush(new CompanyMember(profile.getId(), repUser.getId(), AtsMemberRole.RECRUITER, MemberStatus.ACTIVE));
        PathConnectRepresentative representative = new PathConnectRepresentative(
                profile.getId(), repUser.getId(), owner.getId(), "Sara the Recruiter", "Talent Lead", "Happy to help.");
        representative.accept(OffsetDateTime.now(ZoneOffset.UTC));
        return representativeRepository.saveAndFlush(representative);
    }

    private PathConnectReport createOpenReport(User reporter, PathConnectRepresentative representative) {
        return reportRepository.save(new PathConnectReport(
                reporter.getId(), representative.getId(), null, ReportReason.HARASSMENT, "Inappropriate messages."));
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
    void nonAdminCannotListReports() throws Exception {
        mockMvc.perform(get("/api/v1/admin/path-connect-reports").with(asUser(createUser(Role.COMPANY))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminDismissesAReportWithoutRevokingTheRepresentative() throws Exception {
        User admin = createUser(Role.ADMIN);
        User owner = createUser(Role.COMPANY);
        User repUser = createUser(Role.COMPANY);
        PathConnectRepresentative representative = createActiveRepresentative(owner, repUser);
        User reporter = createUser(Role.INTERN);
        PathConnectReport report = createOpenReport(reporter, representative);

        mockMvc.perform(get("/api/v1/admin/path-connect-reports").queryParam("status", "OPEN").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + report.getId() + "')]").exists());

        mockMvc.perform(patch("/api/v1/admin/path-connect-reports/" + report.getId() + "/review")
                        .with(asUser(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "DISMISSED", "resolutionNote", "No evidence found.",
                                "revokeRepresentative", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"))
                .andExpect(jsonPath("$.reviewedByAdminEmail").value(admin.getEmail()));

        PathConnectRepresentative reloaded = representativeRepository.findById(representative.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(RepresentativeStatus.ACTIVE);

        mockMvc.perform(patch("/api/v1/admin/path-connect-reports/" + report.getId() + "/review")
                        .with(asUser(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "DISMISSED"))))
                .andExpect(status().isConflict());
    }

    @Test
    void adminReviewingWithRevokeAlsoRevokesTheRepresentativeAndWritesBothAuditEntries() throws Exception {
        User admin = createUser(Role.ADMIN);
        User owner = createUser(Role.COMPANY);
        User repUser = createUser(Role.COMPANY);
        PathConnectRepresentative representative = createActiveRepresentative(owner, repUser);
        User reporter = createUser(Role.INTERN);
        PathConnectReport report = createOpenReport(reporter, representative);

        mockMvc.perform(patch("/api/v1/admin/path-connect-reports/" + report.getId() + "/review")
                        .with(asUser(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("status", "REVIEWED", "resolutionNote", "Confirmed — revoking access.",
                                "revokeRepresentative", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWED"));

        PathConnectRepresentative reloaded = representativeRepository.findById(representative.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(RepresentativeStatus.REVOKED);

        var auditEntries = auditLogRepository.findAllByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                "USER", repUser.getId(), PageRequest.of(0, 10)).getContent();
        assertThat(auditEntries).anySatisfy(entry -> assertThat(entry.getAction()).isEqualTo("PATH_CONNECT_REPORT_REVIEWED"));
        assertThat(auditEntries).anySatisfy(entry -> assertThat(entry.getAction()).isEqualTo("PATH_CONNECT_REPRESENTATIVE_REVOKED"));
    }
}
