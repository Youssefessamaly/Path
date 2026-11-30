package com.internplatform.admin.moderation;

import com.internplatform.admin.audit.AdminAuditLogRepository;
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

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminModerationControllerTest {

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
    void nonAdminCannotListFlags() throws Exception {
        mockMvc.perform(get("/api/v1/admin/moderation-flags").with(asUser(createUser(Role.INTERN))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminRaisesAndResolvesFlagOnARealUser() throws Exception {
        User admin = createUser(Role.ADMIN);
        User targetUser = createUser(Role.INTERN);

        String createResponse = mockMvc.perform(post("/api/v1/admin/moderation-flags")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "targetType", "USER",
                                "targetId", targetUser.getId().toString(),
                                "note", "Suspicious repeated applications from this account"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.targetLabel").value(targetUser.getEmail()))
                .andReturn().getResponse().getContentAsString();

        String flagId = objectMapper.readTree(createResponse).get("id").asText();

        assertThat(auditLogRepository.findAllByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                "MODERATION_FLAG", UUID.fromString(flagId), PageRequest.of(0, 10)).getContent())
                .anySatisfy(entry -> assertThat(entry.getAction()).isEqualTo("MODERATION_FLAG_RAISED"));

        mockMvc.perform(get("/api/v1/admin/moderation-flags").queryParam("status", "OPEN").with(asUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + flagId + "')]").exists());

        mockMvc.perform(patch("/api/v1/admin/moderation-flags/" + flagId + "/resolve")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("resolutionNote", "Reviewed — account suspended separately."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedByAdminEmail").value(admin.getEmail()));

        mockMvc.perform(patch("/api/v1/admin/moderation-flags/" + flagId + "/resolve")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("resolutionNote", "Trying again"))))
                .andExpect(status().isConflict());
    }

    @Test
    void flaggingANonexistentTargetReturns404() throws Exception {
        User admin = createUser(Role.ADMIN);

        mockMvc.perform(post("/api/v1/admin/moderation-flags")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "targetType", "USER",
                                "targetId", UUID.randomUUID().toString(),
                                "note", "Does not exist"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankNoteRejected() throws Exception {
        User admin = createUser(Role.ADMIN);
        User targetUser = createUser(Role.COMPANY);

        mockMvc.perform(post("/api/v1/admin/moderation-flags")
                        .with(asUser(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "targetType", "USER",
                                "targetId", targetUser.getId().toString(),
                                "note", ""))))
                .andExpect(status().isBadRequest());
    }
}
