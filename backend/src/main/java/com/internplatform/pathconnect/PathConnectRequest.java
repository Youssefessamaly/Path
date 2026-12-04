package com.internplatform.pathconnect;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** representativeId, not companyProfileId, is the scoping key every company-side query uses —
 *  see CompanyConnectRequestController's class Javadoc for why that matters. */
@Entity
@Table(name = "path_connect_requests")
public class PathConnectRequest {

    @Id
    private UUID id;

    @Column(name = "representative_id", nullable = false)
    private UUID representativeId;

    @Column(name = "intern_user_id", nullable = false)
    private UUID internUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RequestStatus status;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @Column(name = "response_message", length = 1000)
    private String responseMessage;

    @Column(name = "responded_at")
    private OffsetDateTime respondedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PathConnectRequest() {
    }

    public PathConnectRequest(UUID representativeId, UUID internUserId, String message) {
        this.representativeId = representativeId;
        this.internUserId = internUserId;
        this.message = message;
        this.status = RequestStatus.PENDING;
    }

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void respond(RequestStatus status, String responseMessage, OffsetDateTime respondedAt) {
        this.status = status;
        this.responseMessage = responseMessage;
        this.respondedAt = respondedAt;
    }

    public void withdraw() {
        this.status = RequestStatus.WITHDRAWN;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRepresentativeId() {
        return representativeId;
    }

    public UUID getInternUserId() {
        return internUserId;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public String getResponseMessage() {
        return responseMessage;
    }

    public OffsetDateTime getRespondedAt() {
        return respondedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
