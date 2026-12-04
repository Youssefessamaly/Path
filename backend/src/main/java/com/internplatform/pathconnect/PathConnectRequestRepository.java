package com.internplatform.pathconnect;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PathConnectRequestRepository extends JpaRepository<PathConnectRequest, UUID> {

    List<PathConnectRequest> findAllByInternUserIdOrderByCreatedAtDesc(UUID internUserId);

    Optional<PathConnectRequest> findByIdAndInternUserId(UUID id, UUID internUserId);

    Optional<PathConnectRequest> findByInternUserIdAndRepresentativeIdAndStatus(
            UUID internUserId, UUID representativeId, RequestStatus status);

    List<PathConnectRequest> findAllByRepresentativeIdOrderByCreatedAtDesc(UUID representativeId);

    Optional<PathConnectRequest> findByIdAndRepresentativeId(UUID id, UUID representativeId);

    /** Company-wide, not per-representative — monthly_request_capacity is a company setting,
     *  so capacity is shared across every representative at that company. Deliberately a plain
     *  (unlocked) count: PathConnectQuotaService accepts a small race window here in exchange
     *  for never serializing unrelated students against each other over a soft operational
     *  signal — see that class's Javadoc. */
    @Query("""
            select count(r) from PathConnectRequest r
            where r.representativeId in (
                select rep.id from PathConnectRepresentative rep where rep.companyProfileId = :companyProfileId
            )
            and r.createdAt >= :start and r.createdAt < :end
            """)
    long countForCompanyInRange(
            @Param("companyProfileId") UUID companyProfileId,
            @Param("start") OffsetDateTime start,
            @Param("end") OffsetDateTime end);
}
