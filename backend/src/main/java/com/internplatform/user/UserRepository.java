package com.internplatform.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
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
}