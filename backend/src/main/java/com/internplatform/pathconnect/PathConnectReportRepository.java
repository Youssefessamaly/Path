package com.internplatform.pathconnect;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface PathConnectReportRepository extends JpaRepository<PathConnectReport, UUID> {

    @Query("select r from PathConnectReport r where :status is null or r.status = :status order by r.createdAt desc")
    Page<PathConnectReport> search(@Param("status") ReportStatus status, Pageable pageable);
}
