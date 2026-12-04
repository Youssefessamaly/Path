package com.internplatform.pathconnect;

import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Student-side request creation/history/withdraw. Order of checks in create() matters and is
 * deliberate: entitlement first (so a non-subscriber gets a clear 402, never a confusing 404
 * about a representative they were never going to be allowed to contact anyway).
 */
@Service
public class PathConnectRequestService {

    private final PathConnectRequestRepository requestRepository;
    private final PathConnectDirectoryService directoryService;
    private final EntitlementService entitlementService;

    public PathConnectRequestService(
            PathConnectRequestRepository requestRepository,
            PathConnectDirectoryService directoryService,
            EntitlementService entitlementService
    ) {
        this.requestRepository = requestRepository;
        this.directoryService = directoryService;
        this.entitlementService = entitlementService;
    }

    @Transactional
    public ConnectRequestResponse create(UUID internUserId, CreateConnectRequestRequest request) {
        entitlementService.requireActive(internUserId);
        RepresentativeDirectoryEntry representative = directoryService.getAvailableRepresentative(request.representativeId());

        PathConnectRequest saved = requestRepository.saveAndFlush(
                new PathConnectRequest(representative.representativeId(), internUserId, request.message()));

        return toResponse(saved, representative);
    }

    @Transactional(readOnly = true)
    public List<ConnectRequestResponse> listMine(UUID internUserId) {
        return requestRepository.findAllByInternUserIdOrderByCreatedAtDesc(internUserId).stream()
                .map(this::toResponseWithLookup)
                .toList();
    }

    @Transactional
    public ConnectRequestResponse withdraw(UUID internUserId, UUID requestId) {
        PathConnectRequest request = requestRepository.findByIdAndInternUserId(requestId, internUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a pending request can be withdrawn");
        }
        request.withdraw();
        return toResponseWithLookup(requestRepository.saveAndFlush(request));
    }

    private ConnectRequestResponse toResponseWithLookup(PathConnectRequest request) {
        RepresentativeDirectoryEntry representative = directoryService.getRepresentativeForDisplay(request.getRepresentativeId());
        return toResponse(request, representative);
    }

    private ConnectRequestResponse toResponse(PathConnectRequest request, RepresentativeDirectoryEntry representative) {
        return new ConnectRequestResponse(
                request.getId(),
                request.getRepresentativeId(),
                representative != null ? representative.displayName() : null,
                representative != null ? representative.companyName() : null,
                request.getStatus(),
                request.getMessage(),
                request.getResponseMessage(),
                request.getRespondedAt(),
                request.getCreatedAt()
        );
    }
}
