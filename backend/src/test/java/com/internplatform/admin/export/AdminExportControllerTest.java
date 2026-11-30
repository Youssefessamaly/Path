package com.internplatform.admin.export;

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

import java.util.UUID;
import java.util.function.Consumer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminExportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User createUser(Role role) {
        return userRepository.saveAndFlush(
                new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), role));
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
    void nonAdminCannotExportUsers() throws Exception {
        mockMvc.perform(get("/api/v1/admin/export/users.csv").with(asUser(createUser(Role.COMPANY))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminExportsUsersAsCsvWithHeaderRow() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/admin/export/users.csv").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("path-users.csv")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"id\",\"email\",\"role\",\"enabled\",\"createdAt\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(intern.getEmail())));
    }

    @Test
    void adminExportsCompaniesAsCsv() throws Exception {
        User admin = createUser(Role.ADMIN);

        mockMvc.perform(get("/api/v1/admin/export/companies.csv").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
    }

    @Test
    void invalidRoleFilterOnExportRejected() throws Exception {
        mockMvc.perform(get("/api/v1/admin/export/users.csv")
                        .queryParam("role", "NOPE")
                        .with(asUser(createUser(Role.ADMIN))))
                .andExpect(status().isBadRequest());
    }
}
