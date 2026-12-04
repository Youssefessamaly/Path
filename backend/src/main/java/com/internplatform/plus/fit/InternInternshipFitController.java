package com.internplatform.plus.fit;

import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** PATH Plus-gated — see the PATH Plus implementation plan, Phase 4. */
@RestController
@RequestMapping("/api/v1/intern/plus/internship-fit")
public class InternInternshipFitController {

    private final InternshipFitService fitService;
    private final InternProfileRepository internProfileRepository;
    private final EntitlementService entitlementService;

    public InternInternshipFitController(
            InternshipFitService fitService,
            InternProfileRepository internProfileRepository,
            EntitlementService entitlementService
    ) {
        this.fitService = fitService;
        this.internProfileRepository = internProfileRepository;
        this.entitlementService = entitlementService;
    }

    @GetMapping("/{internshipId}")
    public InternshipFitResult get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID internshipId) {
        UUID userId = UUID.fromString(jwt.getSubject());
        entitlementService.requireActive(userId);

        UUID internProfileId = internProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"))
                .getId();
        return fitService.getOrGenerate(internProfileId, internshipId);
    }
}
