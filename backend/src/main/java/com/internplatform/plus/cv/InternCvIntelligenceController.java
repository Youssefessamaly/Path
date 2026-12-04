package com.internplatform.plus.cv;

import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** PATH Plus-gated (EntitlementService.requireActive) — see the PATH Plus implementation
 *  plan, Phase 4. */
@RestController
@RequestMapping("/api/v1/intern/plus/cv-analysis")
public class InternCvIntelligenceController {

    private final CvIntelligenceService cvIntelligenceService;
    private final InternProfileRepository internProfileRepository;
    private final EntitlementService entitlementService;

    public InternCvIntelligenceController(
            CvIntelligenceService cvIntelligenceService,
            InternProfileRepository internProfileRepository,
            EntitlementService entitlementService
    ) {
        this.cvIntelligenceService = cvIntelligenceService;
        this.internProfileRepository = internProfileRepository;
        this.entitlementService = entitlementService;
    }

    @GetMapping
    public CvAnalysisResult get(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        entitlementService.requireActive(userId);

        UUID internProfileId = internProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"))
                .getId();
        return cvIntelligenceService.getOrGenerate(internProfileId);
    }
}
