package com.internplatform.subscription.admin;

import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Proves app.subscription.manual-grant-enabled=false (application-prod.yml's value) removes
 *  the bean itself, not just the route — the same guarantee production actually runs under.
 *  A separate @SpringBootTest properties set means this test gets its own, separately-cached
 *  Spring context from every other test in the suite. */
@SpringBootTest(properties = "app.subscription.manual-grant-enabled=false")
@AutoConfigureMockMvc
@Transactional
class SandboxSubscriptionGrantDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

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
    void controllerBeanDoesNotExistWhenDisabled() {
        assertThat(applicationContext.getBeanNamesForType(SandboxSubscriptionGrantController.class)).isEmpty();
    }

    @Test
    void endpointIsUnreachableWhenDisabledEvenForAnAdmin() throws Exception {
        User admin = userRepository.saveAndFlush(
                new User("admin-" + UUID.randomUUID() + "@example.test",
                        passwordEncoder.encode("Password123!"), Role.ADMIN));

        mockMvc.perform(post("/api/v1/admin/subscriptions/manual-grant")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", UUID.randomUUID().toString(), "productId", "x"))))
                .andExpect(status().isNotFound());
    }
}
