package com.internplatform.companyprofile;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompanyProfileRepository extends JpaRepository<CompanyProfile, UUID> {

    Optional<CompanyProfile> findByUserId(UUID userId);

    /** Oldest-first — a pending review queue should be worked in the order requests arrived. */
    List<CompanyProfile> findAllByApprovalStatusOrderByCreatedAtAsc(ApprovalStatus approvalStatus);

    long countByApprovalStatus(ApprovalStatus approvalStatus);

    /**
     * Admin company search: both filters are optional (null = no filter on that field).
     * namePattern must already be a ready-made, lowercased LIKE pattern (e.g. "%nile%") built
     * by the caller (see AdminCompanyService) — see UserRepository.search for why this is never
     * built with concat()/lower() here on a possibly-null bind parameter.
     */
    @Query("select c from CompanyProfile c "
            + "where (:approvalStatus is null or c.approvalStatus = :approvalStatus) "
            + "and (:namePattern is null or lower(c.companyName) like :namePattern) "
            + "order by c.createdAt desc")
    Page<CompanyProfile> search(
            @Param("approvalStatus") ApprovalStatus approvalStatus,
            @Param("namePattern") String namePattern,
            Pageable pageable);
}
