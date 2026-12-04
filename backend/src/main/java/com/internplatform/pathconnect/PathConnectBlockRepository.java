package com.internplatform.pathconnect;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PathConnectBlockRepository extends JpaRepository<PathConnectBlock, UUID> {

    boolean existsByInternUserIdAndRepresentativeId(UUID internUserId, UUID representativeId);

    Optional<PathConnectBlock> findByInternUserIdAndRepresentativeId(UUID internUserId, UUID representativeId);

    List<PathConnectBlock> findAllByInternUserIdOrderByCreatedAtDesc(UUID internUserId);
}
