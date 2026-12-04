package com.internplatform.pathconnect;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Student-safety actions, combined since both are small and scoped to the caller's own
 *  identity only — see PathConnectSafetyService's class Javadoc. */
@RestController
@RequestMapping("/api/v1/intern/path-connect")
public class PathConnectSafetyController {

    private final PathConnectSafetyService safetyService;

    public PathConnectSafetyController(PathConnectSafetyService safetyService) {
        this.safetyService = safetyService;
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse report(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReportRepresentativeRequest request) {
        return safetyService.report(currentUserId(jwt), request);
    }

    @PostMapping("/blocks")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BlockRepresentativeRequest request) {
        safetyService.block(currentUserId(jwt), request.representativeId());
    }

    @GetMapping("/blocks")
    public List<BlockResponse> listBlocks(@AuthenticationPrincipal Jwt jwt) {
        return safetyService.listBlocks(currentUserId(jwt));
    }

    @DeleteMapping("/blocks/{representativeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID representativeId) {
        safetyService.unblock(currentUserId(jwt), representativeId);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
