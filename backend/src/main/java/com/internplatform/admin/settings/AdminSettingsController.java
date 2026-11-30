package com.internplatform.admin.settings;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADMIN-only, read-only platform configuration. Access is enforced entirely by SecurityConfig
 * (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")). There is no write endpoint here on
 * purpose — nothing in this increment lets the dashboard change production configuration; see
 * AdminSettingsResponse for exactly why each field is safe to display.
 */
@RestController
@RequestMapping("/api/v1/admin/settings")
public class AdminSettingsController {

    private final String aiEvidenceAnalysisMode;
    private final boolean aiEvidenceAnalysisPrivacyReviewPassed;
    private final String aiRubricDraftMode;
    private final String supportNotificationEmail;

    public AdminSettingsController(
            @Value("${app.ai.evidence-analysis.mode}") String aiEvidenceAnalysisMode,
            @Value("${app.ai.evidence-analysis.privacy-review-passed}") boolean aiEvidenceAnalysisPrivacyReviewPassed,
            @Value("${app.ai.rubric-draft.mode}") String aiRubricDraftMode,
            @Value("${app.support.notification-email}") String supportNotificationEmail
    ) {
        this.aiEvidenceAnalysisMode = aiEvidenceAnalysisMode;
        this.aiEvidenceAnalysisPrivacyReviewPassed = aiEvidenceAnalysisPrivacyReviewPassed;
        this.aiRubricDraftMode = aiRubricDraftMode;
        this.supportNotificationEmail = supportNotificationEmail;
    }

    @GetMapping
    public AdminSettingsResponse getSettings() {
        return new AdminSettingsResponse(
                aiEvidenceAnalysisMode,
                aiEvidenceAnalysisPrivacyReviewPassed,
                aiRubricDraftMode,
                supportNotificationEmail
        );
    }
}
