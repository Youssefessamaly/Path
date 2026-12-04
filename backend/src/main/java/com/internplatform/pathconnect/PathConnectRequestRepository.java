package com.internplatform.pathconnect;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PathConnectRequestRepository extends JpaRepository<PathConnectRequest, UUID> {

    List<PathConnectRequest> findAllByInternUserIdOrderByCreatedAtDesc(UUID internUserId);

    Optional<PathConnectRequest> findByIdAndInternUserId(UUID id, UUID internUserId);

    List<PathConnectRequest> findAllByRepresentativeIdOrderByCreatedAtDesc(UUID representativeId);

    Optional<PathConnectRequest> findByIdAndRepresentativeId(UUID id, UUID representativeId);

    long countByRepresentativeIdAndCreatedAtBetween(UUID representativeId, OffsetDateTime start, OffsetDateTime end);
}
