package com.internplatform.internshipapplication;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /** Paginated variant of findAllByInternshipIdOrderByAppliedAtDesc — used by the screening
     *  summary list (ScreeningService) so it never loads an internship's full applicant list
     *  at once. */
    @Query(value="SELECT * FROM moderation_visible_applications WHERE internship_id=:internshipId ORDER BY applied_at DESC", countQuery="SELECT count(*) FROM moderation_visible_applications WHERE internship_id=:internshipId", nativeQuery=true)
    Page<InternshipApplication> findByInternshipIdOrderByAppliedAtDesc(@Param("internshipId") UUID internshipId, Pageable pageable);
}
