package com.internplatform.admin.moderation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ModerationFlagRepository extends JpaRepository<ModerationFlag, UUID> {

    Page<ModerationFlag> findAllByTargetTypeAndTargetIdOrderByCreatedAtDesc(
            ModerationTargetType targetType, UUID targetId, Pageable pageable);

    /** status is optional (null = no filter) — defaults to showing everything, letting the
     *  caller narrow to the OPEN queue when that's what the admin wants to work. */
    @Query("select f from ModerationFlag f "
            + "where (:status is null or f.status = :status) "
            + "order by f.createdAt desc")
    Page<ModerationFlag> search(@Param("status") ModerationFlagStatus status, Pageable pageable);
}
