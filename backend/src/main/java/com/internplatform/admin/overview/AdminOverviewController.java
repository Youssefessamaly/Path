package com.internplatform.admin.overview;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADMIN-only platform overview/dashboard statistics. Access is enforced entirely by
 * SecurityConfig (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")) — see
 * AdminCompanyRequestController for the same convention.
 */
@RestController
@RequestMapping("/api/v1/admin/overview")
public class AdminOverviewController {

    private final AdminOverviewService adminOverviewService;

    public AdminOverviewController(AdminOverviewService adminOverviewService) {
        this.adminOverviewService = adminOverviewService;
    }

    /** days controls the "recent" window (registrations/postings/applications) — defaults to a
     *  rolling 30 days; every other figure on the response is a platform-wide total regardless
     *  of this parameter. */
    @GetMapping
    public AdminOverviewResponse getOverview(@RequestParam(defaultValue = "30") int days) {
        return adminOverviewService.getOverview(days);
    }
}
