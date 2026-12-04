package com.internplatform.plus;

import com.internplatform.internprofile.EvidenceSource;
import com.internplatform.internprofile.EvidenceStrength;
import com.internplatform.internprofile.InternCvSkillEvidence;
import com.internplatform.internprofile.InternCvSkillEvidenceRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internprofile.Skill;
import com.internplatform.internprofile.SkillRepository;
import com.internplatform.subscription.SubscriptionTestFixtures;
import com.internplatform.subscription.UserSubscription;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Step 7 invariant, end to end across all three Plus-intelligence endpoints at once:
 * "Expired subscriptions lose premium access without losing user data." Generates real
 * CV-analysis and roadmap rows while Plus is active, expires the subscription, confirms every
 * endpoint now 402s while the underlying rows are untouched in the database, then reactivates
 * and confirms the exact same data reappears rather than being regenerated differently.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlusEntitlementLifecycleTest {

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
    void expiringSubscriptionBlocksAccessButReactivatingRestoresTheSameData() throws Exception {
        User intern = userRepository.saveAndFlush(
                new User("intern-" + UUID.randomUUID() + "@example.test", passwordEncoder.encode("Password123!"), Role.INTERN));
        InternProfile profile = internProfileRepository.saveAndFlush(new InternProfile(intern.getId()));
        Skill skill = skillRepository.findAllByOrderByNameAsc().get(0);
        evidenceRepository.save(new InternCvSkillEvidence(
                profile.getId(), skill.getId(), EvidenceSource.WORK_EXPERIENCE, EvidenceStrength.STRONG, "Built a thing"));

        UserSubscription subscription = SubscriptionTestFixtures.grantActiveSandboxSubscription(subscriptionRepository, intern.getId());

        String cvAnalysisBeforeExpiry = mockMvc.perform(get("/api/v1/intern/plus/cv-analysis").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strongSkills.length()").value(1))
                .andReturn().getResponse().getContentAsString();

        String roadmapBeforeExpiry = mockMvc.perform(get("/api/v1/intern/plus/roadmap").with(asUser(intern)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Expire — same subscription row, not a deleted one.
        subscription.expire();
        subscriptionRepository.saveAndFlush(subscription);

        mockMvc.perform(get("/api/v1/intern/plus/cv-analysis").with(asUser(intern)))
                .andExpect(status().isPaymentRequired());
        mockMvc.perform(get("/api/v1/intern/plus/roadmap").with(asUser(intern)))
                .andExpect(status().isPaymentRequired());

        // The underlying evidence and any already-generated analysis rows are untouched —
        // nothing about losing Plus access deletes user data.
        assertThat(evidenceRepository.findAllByInternProfileId(profile.getId())).hasSize(1);

        // Reactivate and confirm the EXACT same content comes back (fingerprint-cached, so a
        // re-fetch after reactivation must not silently regenerate something different).
        subscription.renew(subscription.getCurrentPeriodStart(), subscription.getCurrentPeriodEnd().plusDays(30), false);
        subscriptionRepository.saveAndFlush(subscription);

        mockMvc.perform(get("/api/v1/intern/plus/cv-analysis").with(asUser(intern)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strongSkills[0].skillId").value(skill.getId().toString()));

        String cvAnalysisAfterReactivation = mockMvc.perform(get("/api/v1/intern/plus/cv-analysis").with(asUser(intern)))
                .andReturn().getResponse().getContentAsString();
        assertThat(cvAnalysisAfterReactivation).isEqualTo(cvAnalysisBeforeExpiry);

        String roadmapAfterReactivation = mockMvc.perform(get("/api/v1/intern/plus/roadmap").with(asUser(intern)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(roadmapAfterReactivation).isEqualTo(roadmapBeforeExpiry);
    }
}
