package com.internplatform.admin.settings;

/**
 * Read-only, non-sensitive platform configuration — no secret, credential, database connection
 * string, or irreversible infrastructure control is ever exposed here (see the Platform rule
 * against exposing production environment secrets through the dashboard). Every field here is
 * already either public (the support email is printed on the public support page) or a plain
 * on/off mode flag with no bearing on security if known.
 */
public record AdminSettingsResponse(
        String aiEvidenceAnalysisMode,
        boolean aiEvidenceAnalysisPrivacyReviewPassed,
        String aiRubricDraftMode,
        String supportNotificationEmail
) {
}
