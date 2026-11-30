package com.internplatform.admin.users;

import com.internplatform.admin.audit.AdminAuditLogRepository;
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
class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminAuditLogRepository auditLogRepository;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(
                        role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"),
                        role
                )
        );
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
    void nonAdminCannotListUsers() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/admin/users").with(asUser(intern)))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminListsUsers() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/admin/users").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + intern.getId() + "')]").exists());
    }

    @Test
    void adminFiltersUsersByRole() throws Exception {
        User admin = createUser(Role.ADMIN);
        User company = createUser(Role.COMPANY);

        mockMvc.perform(get("/api/v1/admin/users").queryParam("role", "COMPANY").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + company.getId() + "')]").exists());

        mockMvc.perform(get("/api/v1/admin/users").queryParam("role", "INTERN").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + company.getId() + "')]").doesNotExist());
    }

    @Test
    void adminSearchesUsersByEmailFragment() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);
        String fragment = intern.getEmail().substring(0, 10);

        mockMvc.perform(get("/api/v1/admin/users").queryParam("search", fragment).with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + intern.getId() + "')]").exists());
    }

    @Test
    void invalidRoleFilterRejected() throws Exception {
        User admin = createUser(Role.ADMIN);

        mockMvc.perform(get("/api/v1/admin/users").queryParam("role", "NOT_A_ROLE").with(asUser(admin)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminViewsUserDetail() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/admin/users/" + intern.getId()).with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(intern.getEmail()))
                .andExpect(jsonPath("$.role").value("INTERN"))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void unknownUserReturns404() throws Exception {
        User admin = createUser(Role.ADMIN);

        mockMvc.perform(get("/api/v1/admin/users/" + UUID.randomUUID()).with(asUser(admin)))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminSuspendsAndReactivatesUser() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(patch("/api/v1/admin/users/" + intern.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        assertThat(userRepository.findById(intern.getId()).orElseThrow().isEnabled()).isFalse();
        assertThat(auditLogRepository.findAllByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                "USER", intern.getId(), org.springframework.data.domain.PageRequest.of(0, 10)).getContent())
                .anySatisfy(entry -> assertThat(entry.getAction()).isEqualTo("USER_SUSPENDED"));

        mockMvc.perform(patch("/api/v1/admin/users/" + intern.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void adminCannotSuspendAnotherAdmin() throws Exception {
        User admin = createUser(Role.ADMIN);
        User otherAdmin = createUser(Role.ADMIN);

        mockMvc.perform(patch("/api/v1/admin/users/" + otherAdmin.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("enabled", false))))
                .andExpect(status().isForbidden());

        assertThat(userRepository.findById(otherAdmin.getId()).orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void missingEnabledFieldRejected() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(patch("/api/v1/admin/users/" + intern.getId() + "/status")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of())))
                .andExpect(status().isBadRequest());
    }
}
