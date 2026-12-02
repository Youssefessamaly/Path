package com.internplatform.moderation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ModerationController {
    private final ModerationService service;
    public ModerationController(ModerationService service) { this.service=service; }
    public record ReportRequest(@NotNull ModerationService.TargetType targetType, @NotNull UUID contextId,
                                @NotNull ModerationService.Reason reason, @Size(max=1000) String details) {}
    public record BlockRequest(@NotNull UUID contextId) {}
    public record DecisionRequest(@NotNull ModerationService.Decision decision) {}
    private UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
    @PostMapping({"/intern/moderation/reports","/company/moderation/reports"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void report(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ReportRequest r) { service.report(user(jwt),r.targetType(),r.contextId(),r.reason(),r.details()); }
    @PostMapping({"/intern/moderation/blocks","/company/moderation/blocks"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody BlockRequest r) { service.block(user(jwt),r.contextId()); }
    @PostMapping("/intern/moderation/hidden-listings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hide(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody BlockRequest r) { service.hideListing(user(jwt),r.contextId()); }
    @GetMapping({"/intern/moderation/blocks","/company/moderation/blocks"})
    public List<ModerationService.Block> blocks(@AuthenticationPrincipal Jwt jwt) { return service.blocks(user(jwt)); }
    @DeleteMapping({"/intern/moderation/blocks/{id}","/company/moderation/blocks/{id}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { service.unblock(user(jwt),id); }
    @GetMapping("/admin/moderation/reports")
    public List<ModerationService.Report> reports(@RequestParam(defaultValue="PENDING") String status,@RequestParam(defaultValue="0") int offset) { return service.reports(status,offset); }
    @PatchMapping("/admin/moderation/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decide(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody DecisionRequest r) { service.decide(user(jwt),id,r.decision()); }
}
