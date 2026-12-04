package com.internplatform.pathconnect;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** See CompanyConnectRequestService's class Javadoc for the representative-scoped isolation
 *  guarantee this controller relies on. */
@RestController
@RequestMapping("/api/v1/company/path-connect/requests")
public class CompanyConnectRequestController {

    private final CompanyConnectRequestService requestService;

    public CompanyConnectRequestController(CompanyConnectRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public List<RepresentativeInboxRequestResponse> listMyInbox(@AuthenticationPrincipal Jwt jwt) {
        return requestService.listMyInbox(currentUserId(jwt));
    }

    @PatchMapping("/{requestId}/respond")
    public RepresentativeInboxRequestResponse respond(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID requestId,
            @Valid @RequestBody RespondToRequestRequest request
    ) {
        return requestService.respond(currentUserId(jwt), requestId, request);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
