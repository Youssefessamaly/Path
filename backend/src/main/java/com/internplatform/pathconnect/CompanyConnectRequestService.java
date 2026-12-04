package com.internplatform.pathconnect;

import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Every query here is scoped to the CALLER's OWN representative_id (resolved fresh via
 * PathConnectRepresentativeGuard on every call) — never to companyProfileId. That is what
 * makes it structurally impossible for Representative A to see or respond to Representative
 * B's inbox, even though they work at the same company.
 */
@Service
public class CompanyConnectRequestService {

    private final PathConnectRequestRepository requestRepository;
    private final PathConnectRepresentativeGuard representativeGuard;
    private final InternProfileRepository internProfileRepository;

    public CompanyConnectRequestService(
            PathConnectRequestRepository requestRepository,
            PathConnectRepresentativeGuard representativeGuard,
            InternProfileRepository internProfileRepository
    ) {
        this.requestRepository = requestRepository;
        this.representativeGuard = representativeGuard;
        this.internProfileRepository = internProfileRepository;
    }

    @Transactional(readOnly = true)
    public List<RepresentativeInboxRequestResponse> listMyInbox(UUID userId) {
        PathConnectRepresentative representative = representativeGuard.requireActiveRepresentative(userId);
        return requestRepository.findAllByRepresentativeIdOrderByCreatedAtDesc(representative.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public RepresentativeInboxRequestResponse respond(UUID userId, UUID requestId, RespondToRequestRequest body) {
        if (body.status() != RequestStatus.ACCEPTED && body.status() != RequestStatus.DECLINED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status must be ACCEPTED or DECLINED");
        }

        PathConnectRepresentative representative = representativeGuard.requireActiveRepresentative(userId);
        PathConnectRequest request = requestRepository.findByIdAndRepresentativeId(requestId, representative.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This request has already been responded to");
        }

        request.respond(body.status(), body.responseMessage(), OffsetDateTime.now(ZoneOffset.UTC));
        return toResponse(requestRepository.saveAndFlush(request));
    }

    private RepresentativeInboxRequestResponse toResponse(PathConnectRequest request) {
        String internDisplayName = internProfileRepository.findByUserId(request.getInternUserId())
                .map(this::fullName)
                .orElse(null);
        return new RepresentativeInboxRequestResponse(
                request.getId(),
                request.getInternUserId(),
                internDisplayName,
                request.getStatus(),
                request.getMessage(),
                request.getResponseMessage(),
                request.getRespondedAt(),
                request.getCreatedAt()
        );
    }

    private String fullName(InternProfile profile) {
        String first = profile.getFirstName();
        String last = profile.getLastName();
        if (first == null && last == null) {
            return null;
        }
        return ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
    }
}
