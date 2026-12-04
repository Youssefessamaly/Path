package com.internplatform.pathconnect;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "path_connect_blocks")
public class PathConnectBlock {

    @Id
    private UUID id;

    @Column(name = "intern_user_id", nullable = false)
    private UUID internUserId;

    @Column(name = "representative_id", nullable = false)
    private UUID representativeId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected PathConnectBlock() {
    }

    public PathConnectBlock(UUID internUserId, UUID representativeId) {
        this.internUserId = internUserId;
        this.representativeId = representativeId;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public UUID getInternUserId() {
        return internUserId;
    }

    public UUID getRepresentativeId() {
        return representativeId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
