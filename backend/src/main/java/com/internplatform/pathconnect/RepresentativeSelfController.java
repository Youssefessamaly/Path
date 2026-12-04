package com.internplatform.pathconnect;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Any COMPANY-role user may call these for their own record — no owner/approval gate, since
 *  this is the invited person acting for themselves. */
@RestController
@RequestMapping("/api/v1/company/path-connect/representatives/me")
public class RepresentativeSelfController {

    private final RepresentativeSelfService selfService;

    public RepresentativeSelfController(RepresentativeSelfService selfService) {
        this.selfService = selfService;
    }

    @GetMapping
    public RepresentativeResponse getMine(@AuthenticationPrincipal Jwt jwt) {
        return selfService.getMine(currentUserId(jwt));
    }

    @PatchMapping("/accept")
    public RepresentativeResponse accept(@AuthenticationPrincipal Jwt jwt) {
        return selfService.accept(currentUserId(jwt));
    }

    @PatchMapping("/decline")
    public RepresentativeResponse decline(@AuthenticationPrincipal Jwt jwt) {
        return selfService.decline(currentUserId(jwt));
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
