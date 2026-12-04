package com.internplatform.pathconnect;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Free for every intern — access is gated only by SecurityConfig's existing
 *  /api/v1/intern/** matcher (hasRole("INTERN")), no entitlement check. Only submitting a
 *  request (PathConnectRequestController) is Plus-gated. */
@RestController
@RequestMapping("/api/v1/intern/path-connect/representatives")
public class PathConnectDirectoryController {

    private final PathConnectDirectoryService directoryService;

    public PathConnectDirectoryController(PathConnectDirectoryService directoryService) {
        this.directoryService = directoryService;
    }

    @GetMapping
    public List<RepresentativeDirectoryEntry> list(@AuthenticationPrincipal Jwt jwt) {
        return directoryService.listAvailableRepresentatives(currentUserId(jwt));
    }

    @GetMapping("/{representativeId}")
    public RepresentativeDirectoryEntry get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID representativeId) {
        return directoryService.getAvailableRepresentative(representativeId, currentUserId(jwt));
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
