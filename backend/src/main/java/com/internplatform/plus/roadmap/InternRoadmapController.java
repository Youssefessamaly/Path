package com.internplatform.plus.roadmap;

import com.internplatform.subscription.EntitlementService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** PATH Plus-gated — see the PATH Plus implementation plan, Phase 4. */
@RestController
@RequestMapping("/api/v1/intern/plus/roadmap")
public class InternRoadmapController {

    private final RoadmapService roadmapService;
    private final EntitlementService entitlementService;

    public InternRoadmapController(RoadmapService roadmapService, EntitlementService entitlementService) {
        this.roadmapService = roadmapService;
        this.entitlementService = entitlementService;
    }

    @GetMapping
    public List<RoadmapItemResponse> list(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = currentUserId(jwt);
        entitlementService.requireActive(userId);
        return roadmapService.refreshAndList(userId);
    }

    @PatchMapping("/{itemId}")
    public RoadmapItemResponse updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateRoadmapItemStatusRequest request
    ) {
        UUID userId = currentUserId(jwt);
        entitlementService.requireActive(userId);
        return roadmapService.updateStatus(userId, itemId, request.status());
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
