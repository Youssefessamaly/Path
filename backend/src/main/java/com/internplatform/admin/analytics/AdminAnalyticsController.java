package com.internplatform.admin.analytics;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADMIN-only platform analytics. Access is enforced entirely by SecurityConfig
 * (.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")) — see AdminCompanyRequestController
 * for the same convention.
 */
@RestController
@RequestMapping("/api/v1/admin/analytics")
public class AdminAnalyticsController {

    private final AdminAnalyticsService adminAnalyticsService;

    public AdminAnalyticsController(AdminAnalyticsService adminAnalyticsService) {
        this.adminAnalyticsService = adminAnalyticsService;
    }

    /** days is clamped to [1, 365] by the service — defaults to 30. */
    @GetMapping
    public AdminAnalyticsResponse getAnalytics(@RequestParam(defaultValue = "30") int days) {
        return adminAnalyticsService.getAnalytics(days);
    }
}
