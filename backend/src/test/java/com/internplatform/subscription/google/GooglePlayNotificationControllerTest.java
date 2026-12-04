package com.internplatform.subscription.google;

import com.internplatform.subscription.SubscriptionPurchaseEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GooglePlayNotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SubscriptionPurchaseEventRepository purchaseEventRepository;

    private String pubSubEnvelope(String messageId) {
        String decodedNotification = "{\"subscriptionNotification\":{\"notificationType\":4}}";
        String encoded = Base64.getEncoder().encodeToString(decodedNotification.getBytes());
        return """
                {"message": {"messageId": "%s", "data": "%s", "publishTime": "2026-01-01T00:00:00Z"}, "subscription": "projects/path/subscriptions/rtdn"}
                """.formatted(messageId, encoded);
    }

    @Test
    void validPushMessageIsRecorded() throws Exception {
        String messageId = "msg-" + UUID.randomUUID();

        mockMvc.perform(post("/api/v1/webhooks/google/play-rtdn")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pubSubEnvelope(messageId)))
                .andExpect(status().isOk());

        assertThat(purchaseEventRepository.findByProviderEventId(messageId)).isPresent();
    }

    @Test
    void redeliveredPushMessageIsIgnoredAsADuplicate() throws Exception {
        String messageId = "msg-" + UUID.randomUUID();
        String envelope = pubSubEnvelope(messageId);

        mockMvc.perform(post("/api/v1/webhooks/google/play-rtdn")
                        .contentType(MediaType.APPLICATION_JSON).content(envelope))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/webhooks/google/play-rtdn")
                        .contentType(MediaType.APPLICATION_JSON).content(envelope))
                .andExpect(status().isOk());

        long matchingRows = purchaseEventRepository.findAll().stream()
                .filter(event -> event.getProviderEventId().equals(messageId))
                .count();
        assertThat(matchingRows).isEqualTo(1);
    }
}
