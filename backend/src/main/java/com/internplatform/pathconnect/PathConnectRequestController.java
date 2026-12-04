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

@RestController
@RequestMapping("/api/v1/intern/path-connect/requests")
public class PathConnectRequestController {

    private final PathConnectRequestService requestService;

    public PathConnectRequestController(PathConnectRequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConnectRequestResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateConnectRequestRequest request) {
        return requestService.create(currentUserId(jwt), request);
    }

    @GetMapping
    public List<ConnectRequestResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return requestService.listMine(currentUserId(jwt));
    }

    @PatchMapping("/{requestId}/withdraw")
    public ConnectRequestResponse withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        return requestService.withdraw(currentUserId(jwt), requestId);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
