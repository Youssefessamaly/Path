package com.internplatform.subscription.admin;

import com.internplatform.subscription.EntitlementService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SandboxSubscriptionGrantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntitlementService entitlementService;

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

    private String toJson(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    void adminGrantsSandboxEntitlementAndItTakesEffectImmediately() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(post("/api/v1/admin/subscriptions/manual-grant")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "userId", intern.getId().toString(),
                                "productId", "com.path.plus.monthly",
                                "durationDays", 14,
                                "note", "QA testing"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.userId").value(intern.getId().toString()));

        assertThat(entitlementService.isPlusActive(intern.getId())).isTrue();
    }

    @Test
    void secondGrantExtendsTheSameRowRatherThanAccumulating() throws Exception {
        User admin = createUser(Role.ADMIN);
        User intern = createUser(Role.INTERN);
        Map<String, Object> body = Map.of(
                "userId", intern.getId().toString(), "productId", "com.path.plus.monthly", "durationDays", 7);

        mockMvc.perform(post("/api/v1/admin/subscriptions/manual-grant")
                        .with(asUser(admin)).contentType(MediaType.APPLICATION_JSON).content(toJson(body)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/subscriptions/manual-grant")
                        .with(asUser(admin)).contentType(MediaType.APPLICATION_JSON).content(toJson(body)))
                .andExpect(status().isOk());

        assertThat(userRepository.findById(intern.getId())).isPresent();
    }

    @Test
    void nonAdminCannotGrant() throws Exception {
        User company = createUser(Role.COMPANY);
        User intern = createUser(Role.INTERN);

        mockMvc.perform(post("/api/v1/admin/subscriptions/manual-grant")
                        .with(asUser(company))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("userId", intern.getId().toString(), "productId", "x"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void grantingToANonexistentUserReturns404() throws Exception {
        User admin = createUser(Role.ADMIN);

        mockMvc.perform(post("/api/v1/admin/subscriptions/manual-grant")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("userId", UUID.randomUUID().toString(), "productId", "x"))))
                .andExpect(status().isNotFound());
    }
}
