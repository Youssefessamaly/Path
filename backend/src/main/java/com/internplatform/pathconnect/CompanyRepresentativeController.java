package com.internplatform.pathconnect;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Owner-only — enforced inside RepresentativeInviteService via
 *  CompanyAccessResolver.requireOwner, same convention as every other owner-only company
 *  endpoint. */
@RestController
@RequestMapping("/api/v1/company/path-connect/representatives")
public class CompanyRepresentativeController {

    private final RepresentativeInviteService inviteService;

    public CompanyRepresentativeController(RepresentativeInviteService inviteService) {
        this.inviteService = inviteService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RepresentativeResponse invite(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RepresentativeInviteRequest request) {
        return inviteService.invite(currentUserId(jwt), request);
    }

    @GetMapping
    public List<RepresentativeResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return inviteService.listForCompany(currentUserId(jwt));
    }

    @PatchMapping("/{representativeId}/revoke")
    public RepresentativeResponse revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID representativeId) {
        return inviteService.revoke(currentUserId(jwt), representativeId);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
