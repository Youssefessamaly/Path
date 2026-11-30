package com.internplatform.admin.overview;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminOverviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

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

    @Test
    void nonAdminCannotViewOverview() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/admin/overview").with(asUser(intern)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminViewsOverviewWithRealCounts() throws Exception {
        User admin = createUser(Role.ADMIN);
        createUser(Role.INTERN);
        createUser(Role.COMPANY);

        mockMvc.perform(get("/api/v1/admin/overview").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").isNumber())
                .andExpect(jsonPath("$.totalInterns").isNumber())
                .andExpect(jsonPath("$.totalCompanies").isNumber())
                .andExpect(jsonPath("$.timeRangeDays").value(30));
    }

    @Test
    void adminOverviewRespectsCustomTimeRange() throws Exception {
        User admin = createUser(Role.ADMIN);

        mockMvc.perform(get("/api/v1/admin/overview").queryParam("days", "7").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeRangeDays").value(7));
    }
}
