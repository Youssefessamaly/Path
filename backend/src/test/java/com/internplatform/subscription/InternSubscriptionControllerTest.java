package com.internplatform.subscription;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InternSubscriptionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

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
    void statusForUserWithNoSubscriptionIsInactive() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(get("/api/v1/intern/subscriptions/status").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void statusReflectsAnExistingActiveSubscription() throws Exception {
        User intern = createUser(Role.INTERN);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        subscriptionRepository.saveAndFlush(new UserSubscription(
                intern.getId(), SubscriptionPlatform.SANDBOX_MANUAL, "com.path.plus.monthly", null,
                SubscriptionStatus.ACTIVE, SubscriptionEnvironment.SANDBOX, now, now.plusDays(30), false));

        mockMvc.perform(get("/api/v1/intern/subscriptions/status").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void syncWithNoRealAppStoreCredentialsReturnsCurrentStatusUnchanged() throws Exception {
        User intern = createUser(Role.INTERN);

        mockMvc.perform(post("/api/v1/intern/subscriptions/sync")
                        .with(asUser(intern))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("originalTransactionId", "txn-123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void companyUserCannotAccessInternSubscriptionEndpoints() throws Exception {
        User company = createUser(Role.COMPANY);

        mockMvc.perform(get("/api/v1/intern/subscriptions/status").with(asUser(company)))
                .andExpect(status().isForbidden());
    }
}
