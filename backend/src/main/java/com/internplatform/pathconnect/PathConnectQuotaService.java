package com.internplatform.pathconnect;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Enforces the student's own monthly request cap (concurrency-safe) and the company's shared
 * monthly capacity (best-effort). These two checks are deliberately NOT symmetric:
 *
 * - The student-quota check is a genuine check-then-increment race (two requests from the same
 *   student arriving at almost the same instant could otherwise both read "1 of 2 used" and
 *   both succeed) — insertIfAbsent (lazy row creation) then PESSIMISTIC_WRITE on that exact row
 *   serializes any concurrent attempt for the same student+month.
 * - The company-capacity check is a soft operational signal, not a hard per-student
 *   entitlement; pessimistically locking it would serialize every unrelated student
 *   requesting the same company's representatives against each other, for a limit whose exact
 *   boundary (49 vs. 50 vs. 51 in a given month) has no real business consequence worth that
 *   cost. A small race window here is an accepted tradeoff.
 */
@Service
public class PathConnectQuotaService {

    private static final DateTimeFormatter PERIOD_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final PathConnectRequestQuotaRepository quotaRepository;
    private final PathConnectRequestRepository requestRepository;
    private final PathConnectCompanySettingsRepository settingsRepository;
    private final int studentMonthlyQuota;

    public PathConnectQuotaService(
            PathConnectRequestQuotaRepository quotaRepository,
            PathConnectRequestRepository requestRepository,
            PathConnectCompanySettingsRepository settingsRepository,
            @Value("${pathconnect.student-monthly-quota:2}") int studentMonthlyQuota
    ) {
        this.quotaRepository = quotaRepository;
        this.requestRepository = requestRepository;
        this.settingsRepository = settingsRepository;
        this.studentMonthlyQuota = studentMonthlyQuota;
    }

    /** Must run inside the caller's existing transaction — the lock is only meaningful for the
     *  lifetime of that transaction, and relies on a capacity failure later in the same
     *  transaction rolling the increment back. */
    @Transactional
    public void consumeStudentQuota(UUID internUserId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String periodMonth = PERIOD_FORMAT.format(now);

        quotaRepository.insertIfAbsent(UUID.randomUUID(), internUserId, periodMonth, now);
        PathConnectRequestQuota quota = quotaRepository.lockForUpdate(internUserId, periodMonth)
                .orElseThrow(() -> new IllegalStateException("Quota row should exist after insertIfAbsent"));

        if (quota.getRequestCount() >= studentMonthlyQuota) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "You've reached your PATH Connect request limit for this month");
        }
        quota.increment();
    }

    @Transactional(readOnly = true)
    public void checkCompanyCapacity(UUID companyProfileId) {
        int capacity = settingsRepository.findByCompanyProfileId(companyProfileId)
                .map(PathConnectCompanySettings::getMonthlyRequestCapacity)
                .orElse(PathConnectCompanySettingsResponse.DEFAULT_MONTHLY_REQUEST_CAPACITY);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime startOfMonth = now.withDayOfMonth(1).toLocalDate().atStartOfDay().atOffset(ZoneOffset.UTC);
        OffsetDateTime startOfNextMonth = startOfMonth.plusMonths(1);

        long usedThisMonth = requestRepository.countForCompanyInRange(companyProfileId, startOfMonth, startOfNextMonth);
        if (usedThisMonth >= capacity) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "This company has reached its PATH Connect request capacity for this month");
        }
    }
}
