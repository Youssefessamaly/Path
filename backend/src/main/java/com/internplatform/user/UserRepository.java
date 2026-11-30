package com.internplatform.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByRole(Role role);

    long countByCreatedAtGreaterThanEqual(OffsetDateTime createdAfter);

    Page<User> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /**
     * Admin user search: role, enabled, and emailPattern are each optional (null = no filter on
     * that field). emailPattern must already be a ready-made, lowercased LIKE pattern (e.g.
     * "%jordan%") built by the caller (see AdminUserService) — deliberately not built with
     * concat()/lower() here on a possibly-null bind parameter, which the PostgreSQL JDBC driver
     * cannot type when null and resolves to bytea, producing "function lower(bytea) does not
     * exist" even though the surrounding "is null or" guard means the LIKE itself never runs.
     */
    @Query("select u from User u "
            + "where (:role is null or u.role = :role) "
            + "and (:enabled is null or u.enabled = :enabled) "
            + "and (:emailPattern is null or lower(u.email) like :emailPattern) "
            + "order by u.createdAt desc")
    Page<User> search(
            @Param("role") Role role,
            @Param("enabled") Boolean enabled,
            @Param("emailPattern") String emailPattern,
            Pageable pageable);

    /**
     * Admin analytics: daily registration counts per role since a cutoff, for the
     * registrations-over-time / intern-vs-company-growth charts (see AdminAnalyticsService).
     * Each row is [java.sql.Date day, String role, Number count]. The ::date cast gives a
     * predictable JDBC type (java.sql.Date) regardless of the timestamptz column's time-zone
     * handling — see InternshipRepository/InternshipApplicationRepository's equivalents.
     */
    @Query(value = """
            SELECT (date_trunc('day', created_at))::date AS day, role, COUNT(*) AS cnt
            FROM users
            WHERE created_at >= :since
            GROUP BY day, role
            ORDER BY day
            """, nativeQuery = true)
    List<Object[]> countRegistrationsByDayAndRole(@Param("since") OffsetDateTime since);
}