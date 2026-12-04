package com.internplatform.pathconnect;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PathConnectCompanySettingsRepository extends JpaRepository<PathConnectCompanySettings, UUID> {

    Optional<PathConnectCompanySettings> findByCompanyProfileId(UUID companyProfileId);

    List<PathConnectCompanySettings> findAllByEnabledTrue();
}
