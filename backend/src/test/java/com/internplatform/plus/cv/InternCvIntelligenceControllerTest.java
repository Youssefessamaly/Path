package com.internplatform.plus.cv;

import com.internplatform.internprofile.EvidenceSource;
import com.internplatform.internprofile.EvidenceStrength;
import com.internplatform.internprofile.InternCvSkillEvidence;
import com.internplatform.internprofile.InternCvSkillEvidenceRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internprofile.SkillRepository;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InternCvIntelligenceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private InternProfileRepository internProfileRepository;

    @Autowired
    private InternCvSkillEvidenceRepository evidenceRepository;

    @Autowired
    private SkillRepository skillRepository;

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
    void nonPlusInternCannotAccessCvAnalysis() throws Exception {
        User intern = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        internProfileRepository.saveAndFlush(new InternProfile(intern.getId()));

        mockMvc.perform(get("/api/v1/intern/plus/cv-analysis").with(asUser(intern)))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void plusInternSeesAGroundedAnalysis() throws Exception {
        User intern = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        InternProfile profile = internProfileRepository.saveAndFlush(new InternProfile(intern.getId()));
        UUID skillId = skillRepository.findAllByOrderByNameAsc().get(0).getId();
        evidenceRepository.save(new InternCvSkillEvidence(
                profile.getId(), skillId, EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, "Built a thing"));
        SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        mockMvc.perform(get("/api/v1/intern/plus/cv-analysis").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strongSkills.length()").value(1))
                .andExpect(jsonPath("$.strongSkills[0].skillId").value(skillId.toString()));
    }
}
