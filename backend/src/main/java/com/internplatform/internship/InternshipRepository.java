package com.internplatform.internship;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InternshipRepository extends JpaRepository<Internship, UUID> {

    List<Internship> findAllByCompanyProfileIdOrderByCreatedAtDesc(UUID companyProfileId);

    Optional<Internship> findByIdAndCompanyProfileId(UUID id, UUID companyProfileId);

    List<Internship> findAllByStatusAndApplicationDeadlineGreaterThanEqual(
            InternshipStatus status, LocalDate applicationDeadline);

    Optional<Internship> findByIdAndStatusAndApplicationDeadlineGreaterThanEqual(
            UUID id, InternshipStatus status, LocalDate applicationDeadline);

    long countByStatus(InternshipStatus status);

    long countByCompanyProfileId(UUID companyProfileId);

    long countByCreatedAtGreaterThanEqual(OffsetDateTime createdAfter);

    /** OPEN but past its own application deadline — a listing an admin likely wants to review,
     *  since nothing today auto-closes an internship once its deadline passes. */
    long countByStatusAndApplicationDeadlineLessThan(InternshipStatus status, LocalDate before);

    Page<Internship> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /**
     * Admin internship search: every filter is optional (null = no filter on that field).
     * companyProfileId and status match exactly; titlePattern must already be a ready-made,
     * lowercased LIKE pattern (e.g. "%data analyst%") built by the caller (see
     * AdminInternshipService/AdminCompanyService) — see UserRepository.search for why this is
     * never built with concat()/lower() here on a possibly-null bind parameter.
     */
    @Query("select i from Internship i "
            + "where (:companyProfileId is null or i.companyProfileId = :companyProfileId) "
            + "and (:status is null or i.status = :status) "
            + "and (:titlePattern is null or lower(i.title) like :titlePattern) "
            + "order by i.createdAt desc")
    Page<Internship> search(
            @Param("companyProfileId") UUID companyProfileId,
            @Param("status") InternshipStatus status,
            @Param("titlePattern") String titlePattern,
            Pageable pageable);
}
