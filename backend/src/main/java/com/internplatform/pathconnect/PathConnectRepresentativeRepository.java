package com.internplatform.pathconnect;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PathConnectRepresentativeRepository extends JpaRepository<PathConnectRepresentative, UUID> {

    Optional<PathConnectRepresentative> findByUserId(UUID userId);

    List<PathConnectRepresentative> findAllByCompanyProfileIdOrderByCreatedAtDesc(UUID companyProfileId);

    List<PathConnectRepresentative> findAllByCompanyProfileIdAndStatusOrderByCreatedAtDesc(
            UUID companyProfileId, RepresentativeStatus status);

    Optional<PathConnectRepresentative> findByIdAndCompanyProfileId(UUID id, UUID companyProfileId);
}
