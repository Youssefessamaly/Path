package com.internplatform.internshipapplication;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InternshipApplicationRepository extends JpaRepository<InternshipApplication, UUID> {

    boolean existsByInternshipIdAndInternProfileId(UUID internshipId, UUID internProfileId);

    @Query(value="SELECT EXISTS(SELECT 1 FROM moderation_visible_applications a JOIN internships i ON i.id=a.internship_id WHERE i.company_profile_id=:companyId AND a.intern_profile_id=:internId)", nativeQuery=true)
    boolean existsForCompanyAndIntern(@Param("companyId") UUID companyId, @Param("internId") UUID internId);

    /** Used to freeze an internship's application questions once it has received any
     *  application at all — see InternshipApplicationQuestionService. */
    boolean existsByInternshipId(UUID internshipId);

    long countByInternshipId(UUID internshipId);

    List<InternshipApplication> findAllByInternProfileIdOrderByAppliedAtDesc(UUID internProfileId);

    /**
     * Ownership-scoped lookup: resolving by id AND the owning intern profile together means
     * another intern's application simply doesn't match, collapsing to 404 — the same
     * not-found-not-forbidden pattern InternshipRepository.findByIdAndCompanyProfileId uses
     * for company-owned internships, so an application's existence is never leaked to a
     * non-owner.
     */
    Optional<InternshipApplication> findByIdAndInternProfileId(UUID id, UUID internProfileId);

    /** Company-facing applicant list for one internship, newest first — mirrors the intern's
     *  own appliedAt-desc ordering above. */
    @Query(value="SELECT * FROM moderation_visible_applications WHERE internship_id=:internshipId ORDER BY applied_at DESC", nativeQuery=true)
    List<InternshipApplication> findAllByInternshipIdOrderByAppliedAtDesc(@Param("internshipId") UUID internshipId);

    /**
     * Ownership-scoped lookup for the company side: resolving by id AND the owning internship
     * together means an application belonging to a different internship (another company's, or
     * even the same company's other internship) simply doesn't match, collapsing to 404 — same
     * pattern as findByIdAndInternProfileId above.
     */
    @Query(value="SELECT * FROM moderation_visible_applications WHERE id=:id AND internship_id=:internshipId", nativeQuery=true)
    Optional<InternshipApplication> findByIdAndInternshipId(@Param("id") UUID id, @Param("internshipId") UUID internshipId);

    @Query(value="SELECT * FROM moderation_visible_applications WHERE id=:id", nativeQuery=true)
    Optional<InternshipApplication> findVisibleById(@Param("id") UUID id);

    @Query(value="SELECT * FROM moderation_visible_applications WHERE id IN (:ids)", nativeQuery=true)
    List<InternshipApplication> findVisibleByIds(@Param("ids") List<UUID> ids);

    /** Same ownership-scoped, not-found-not-forbidden pattern as findByIdAndInternshipId, but
     *  for a caller that only has the application id (not the internship id) — e.g.
     *  com.internplatform.interviewfeedback, whose endpoints are scoped by applicationId
     *  directly rather than nested under an internship. */
    @Query("select a from InternshipApplication a, Internship i "
            + "where a.id = :applicationId and a.internshipId = i.id and i.companyProfileId = :companyProfileId")
    Optional<InternshipApplication> findByIdAndCompanyProfileId(
            @Param("applicationId") UUID applicationId, @Param("companyProfileId") UUID companyProfileId);

    /** Paginated variant of findAllByInternshipIdOrderByAppliedAtDesc — used by the screening
     *  summary list (ScreeningService) so it never loads an internship's full applicant list
     *  at once. */
    @Query(value="SELECT * FROM moderation_visible_applications WHERE internship_id=:internshipId ORDER BY applied_at DESC", countQuery="SELECT count(*) FROM moderation_visible_applications WHERE internship_id=:internshipId", nativeQuery=true)
    Page<InternshipApplication> findByInternshipIdOrderByAppliedAtDesc(@Param("internshipId") UUID internshipId, Pageable pageable);

    long countByStatus(ApplicationStatus status);

    long countByAppliedAtGreaterThanEqual(OffsetDateTime appliedAfter);

    Page<InternshipApplication> findAllByOrderByAppliedAtDesc(Pageable pageable);

    /**
     * Admin application search: every filter is optional (null = no filter on that field).
     * Deliberately takes internshipId/internProfileId rather than joining on company/title —
     * AdminApplicationService resolves those names from InternshipRepository/UserRepository
     * lookups and filters by id here, keeping this query simple and index-friendly.
     */
    @Query("select a from InternshipApplication a "
            + "where (:internshipId is null or a.internshipId = :internshipId) "
            + "and (:internProfileId is null or a.internProfileId = :internProfileId) "
            + "and (:status is null or a.status = :status) "
            + "order by a.appliedAt desc")
    Page<InternshipApplication> search(
            @Param("internshipId") UUID internshipId,
            @Param("internProfileId") UUID internProfileId,
            @Param("status") ApplicationStatus status,
            Pageable pageable);

    /** Admin analytics: daily application counts since a cutoff — see
     *  UserRepository.countRegistrationsByDayAndRole for why the ::date cast is used. */
    @Query(value = """
            SELECT (date_trunc('day', applied_at))::date AS day, COUNT(*) AS cnt
            FROM internship_applications
            WHERE applied_at >= :since
            GROUP BY day
            ORDER BY day
            """, nativeQuery = true)
    List<Object[]> countApplicationsByDay(@Param("since") OffsetDateTime since);

    /** Admin analytics: company activity leaderboard by applications received, most-active
     *  first. Pageable both limits (top N) and offsets — pass PageRequest.of(0, limit). */
    @Query(value = """
            SELECT i.company_profile_id, COUNT(a.id) AS cnt
            FROM internship_applications a
            JOIN internships i ON i.id = a.internship_id
            GROUP BY i.company_profile_id
            ORDER BY cnt DESC
            """, nativeQuery = true)
    List<Object[]> topCompaniesByApplicationCount(Pageable pageable);
}
