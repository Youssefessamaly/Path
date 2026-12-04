package com.internplatform.plus.roadmap;

import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.subscription.SubscriptionTestFixtures;
import com.internplatform.subscription.UserSubscriptionRepository;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InternRoadmapControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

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
    void nonPlusInternCannotAccessRoadmap() throws Exception {
        User intern = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        internProfileRepository.saveAndFlush(new InternProfile(intern.getId()));

        mockMvc.perform(get("/api/v1/intern/plus/roadmap").with(asUser(intern)))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void plusInternSeesAnEmptyRoadmapWithNoEvidenceYet() throws Exception {
        User intern = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        internProfileRepository.saveAndFlush(new InternProfile(intern.getId()));
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        mockMvc.perform(get("/api/v1/intern/plus/roadmap").with(asUser(intern)))
                .andExpect(status().isOk());
    }
}
