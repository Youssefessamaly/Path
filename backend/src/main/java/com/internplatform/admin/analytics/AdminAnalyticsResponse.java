package com.internplatform.admin.analytics;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Every figure here comes from a real database aggregation query (see AdminAnalyticsService) —
 * nothing is estimated. mostRequiredSkills is this platform's stand-in for "popular internship
 * categories": there is no category field on an internship, so the most defensible real signal
 * is which skills internships most commonly require (see SkillRepository.mostRequiredSkills).
 * There is no daily-active-users, conversion-rate, or retention figure here because no event
 * data exists to support one.
 */
public record AdminAnalyticsResponse(
        int timeRangeDays,
        List<RegistrationTrendPoint> registrationTrend,
        List<CountTrendPoint> internshipPostingTrend,
        List<CountTrendPoint> applicationTrend,
        ApplicationStatusDistribution applicationStatusDistribution,
        List<SkillPopularity> mostRequiredSkills,
        List<CompanyActivity> topCompaniesByInternships,
        List<CompanyActivity> topCompaniesByApplications
) {

    public record RegistrationTrendPoint(LocalDate date, long internCount, long companyCount) {
    }

    public record CountTrendPoint(LocalDate date, long count) {
    }

    public record ApplicationStatusDistribution(long applied, long accepted, long rejected) {
    }

    public record SkillPopularity(UUID skillId, String name, long internshipCount) {
    }

    public record CompanyActivity(UUID companyProfileId, String companyName, long count) {
    }
}
