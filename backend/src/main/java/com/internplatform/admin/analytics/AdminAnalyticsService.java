package com.internplatform.admin.analytics;

import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internshipapplication.ApplicationStatus;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import com.internplatform.internprofile.SkillRepository;
import com.internplatform.user.Role;
import com.internplatform.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Backs the admin Analytics page with real aggregation queries only (see UserRepository,
 * InternshipRepository, InternshipApplicationRepository, SkillRepository — every query this
 * calls groups/counts in the database, never loads a full table into memory).
 */
@Service
public class AdminAnalyticsService {

    private static final int MIN_DAYS = 1;
    private static final int MAX_DAYS = 365;
    private static final int TOP_N = 10;

    private final UserRepository userRepository;
    private final InternshipRepository internshipRepository;
    private final InternshipApplicationRepository applicationRepository;
    private final SkillRepository skillRepository;
    private final CompanyProfileRepository companyProfileRepository;

    public AdminAnalyticsService(
            UserRepository userRepository,
            InternshipRepository internshipRepository,
            InternshipApplicationRepository applicationRepository,
            SkillRepository skillRepository,
            CompanyProfileRepository companyProfileRepository
    ) {
        this.userRepository = userRepository;
        this.internshipRepository = internshipRepository;
        this.applicationRepository = applicationRepository;
        this.skillRepository = skillRepository;
        this.companyProfileRepository = companyProfileRepository;
    }

    @Transactional(readOnly = true)
    public AdminAnalyticsResponse getAnalytics(int requestedDays) {
        int days = Math.min(Math.max(requestedDays <= 0 ? 30 : requestedDays, MIN_DAYS), MAX_DAYS);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate startDate = today.minusDays(days - 1L);
        OffsetDateTime since = startDate.atStartOfDay().atOffset(ZoneOffset.UTC);

        return new AdminAnalyticsResponse(
                days,
                registrationTrend(since, startDate, today),
                countTrend(internshipRepository.countPostingsByDay(since), startDate, today),
                countTrend(applicationRepository.countApplicationsByDay(since), startDate, today),
                applicationStatusDistribution(),
                mostRequiredSkills(),
                topCompaniesByInternships(),
                topCompaniesByApplications()
        );
    }

    private List<AdminAnalyticsResponse.RegistrationTrendPoint> registrationTrend(
            OffsetDateTime since, LocalDate startDate, LocalDate today) {
        Map<LocalDate, long[]> byDay = new HashMap<>(); // [internCount, companyCount]

        for (Object[] row : userRepository.countRegistrationsByDayAndRole(since)) {
            LocalDate day = toLocalDate(row[0]);
            String role = String.valueOf(row[1]);
            long count = toLong(row[2]);
            long[] counts = byDay.computeIfAbsent(day, d -> new long[2]);
            if (Role.INTERN.name().equals(role)) {
                counts[0] += count;
            } else if (Role.COMPANY.name().equals(role)) {
                counts[1] += count;
            }
        }

        List<AdminAnalyticsResponse.RegistrationTrendPoint> points = new ArrayList<>();
        for (LocalDate day = startDate; !day.isAfter(today); day = day.plusDays(1)) {
            long[] counts = byDay.getOrDefault(day, new long[2]);
            points.add(new AdminAnalyticsResponse.RegistrationTrendPoint(day, counts[0], counts[1]));
        }
        return points;
    }

    private List<AdminAnalyticsResponse.CountTrendPoint> countTrend(
            List<Object[]> rows, LocalDate startDate, LocalDate today) {
        Map<LocalDate, Long> byDay = new HashMap<>();
        for (Object[] row : rows) {
            byDay.put(toLocalDate(row[0]), toLong(row[1]));
        }

        List<AdminAnalyticsResponse.CountTrendPoint> points = new ArrayList<>();
        for (LocalDate day = startDate; !day.isAfter(today); day = day.plusDays(1)) {
            points.add(new AdminAnalyticsResponse.CountTrendPoint(day, byDay.getOrDefault(day, 0L)));
        }
        return points;
    }

    private AdminAnalyticsResponse.ApplicationStatusDistribution applicationStatusDistribution() {
        return new AdminAnalyticsResponse.ApplicationStatusDistribution(
                applicationRepository.countByStatus(ApplicationStatus.APPLIED),
                applicationRepository.countByStatus(ApplicationStatus.ACCEPTED),
                applicationRepository.countByStatus(ApplicationStatus.REJECTED)
        );
    }

    private List<AdminAnalyticsResponse.SkillPopularity> mostRequiredSkills() {
        List<AdminAnalyticsResponse.SkillPopularity> results = new ArrayList<>();
        for (Object[] row : skillRepository.mostRequiredSkills(PageRequest.of(0, TOP_N))) {
            results.add(new AdminAnalyticsResponse.SkillPopularity(toUuid(row[0]), String.valueOf(row[1]), toLong(row[2])));
        }
        return results;
    }

    private List<AdminAnalyticsResponse.CompanyActivity> topCompaniesByInternships() {
        List<Object[]> rows = internshipRepository.topCompaniesByInternshipCount(PageRequest.of(0, TOP_N));
        return toCompanyActivity(rows);
    }

    private List<AdminAnalyticsResponse.CompanyActivity> topCompaniesByApplications() {
        List<Object[]> rows = applicationRepository.topCompaniesByApplicationCount(PageRequest.of(0, TOP_N));
        return toCompanyActivity(rows);
    }

    private List<AdminAnalyticsResponse.CompanyActivity> toCompanyActivity(List<Object[]> rows) {
        List<UUID> companyIds = rows.stream().map(row -> toUuid(row[0])).toList();
        Map<UUID, String> namesById = companyProfileRepository.findAllById(companyIds).stream()
                .collect(java.util.stream.Collectors.toMap(CompanyProfile::getId, CompanyProfile::getCompanyName));

        List<AdminAnalyticsResponse.CompanyActivity> results = new ArrayList<>();
        for (Object[] row : rows) {
            UUID companyProfileId = toUuid(row[0]);
            results.add(new AdminAnalyticsResponse.CompanyActivity(
                    companyProfileId, namesById.get(companyProfileId), toLong(row[1])));
        }
        return results;
    }

    /** Native-query result columns can come back as java.sql.Date, java.time.LocalDate, or
     *  java.sql.Timestamp depending on the JDBC driver/Hibernate version — handled defensively
     *  rather than assumed. */
    private LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        throw new IllegalStateException("Unexpected date type in analytics query result: " + value.getClass());
    }

    /** A UUID column read through a native query can come back as java.util.UUID (modern
     *  pgjdbc) or as its String form depending on driver version — handled defensively. */
    private UUID toUuid(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(String.valueOf(value));
    }

    private long toLong(Object value) {
        return ((Number) value).longValue();
    }
}
