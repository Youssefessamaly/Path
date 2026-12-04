package com.internplatform.pathconnect;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface PathConnectRequestQuotaRepository extends JpaRepository<PathConnectRequestQuota, UUID> {

    /** Lazily creates the counter row for this (student, month) if it doesn't exist yet.
     *  ON CONFLICT DO NOTHING means two concurrent first-ever requests in the same month both
     *  succeed at this step — the actual race is resolved by the pessimistic lock below, not
     *  by this insert. */
    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO path_connect_request_quota (id, intern_user_id, period_month, request_count, version, created_at, updated_at)
            VALUES (:id, :internUserId, :periodMonth, 0, 0, :now, :now)
            ON CONFLICT (intern_user_id, period_month) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(
            @Param("id") UUID id,
            @Param("internUserId") UUID internUserId,
            @Param("periodMonth") String periodMonth,
            @Param("now") OffsetDateTime now
    );

    /** Must only ever be called from within an existing transaction (see
     *  PathConnectQuotaService) — this is what actually serializes concurrent
     *  check-then-increment attempts for the same student+month. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from PathConnectRequestQuota q where q.internUserId = :internUserId and q.periodMonth = :periodMonth")
    Optional<PathConnectRequestQuota> lockForUpdate(
            @Param("internUserId") UUID internUserId, @Param("periodMonth") String periodMonth);
}
