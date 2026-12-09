package com.internplatform.pathconnect;

import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Student-side request creation/history/withdraw — every method here is PATH Plus-gated, not
 * only create(): an expired subscriber loses the ability to view/manage existing requests too,
 * consistent with every other Plus feature (the underlying rows are never deleted, only access
 * is gated — see PathConnectQuotaService and the entitlement-lifecycle test). Order of checks
 * in create() is deliberate: entitlement, then the student's own quota, then the company's
 * shared capacity — see PathConnectQuotaService's Javadoc for why those last two aren't
 * symmetric. If capacity fails, the quota increment from the step before it is rolled back
 * along with everything else in this transaction, so a capacity-rejected attempt never
 * actually costs the student part of their monthly allowance.
 */
@Service
public class PathConnectRequestService {

    private final PathConnectRequestRepository requestRepository;
    private final PathConnectDirectoryService directoryService;
    private final EntitlementService entitlementService;
    private final PathConnectQuotaService quotaService;

    public PathConnectRequestService(
            PathConnectRequestRepository requestRepository,
            PathConnectDirectoryService directoryService,
            EntitlementService entitlementService,
            PathConnectQuotaService quotaService
    ) {
        this.requestRepository = requestRepository;
        this.directoryService = directoryService;
        this.entitlementService = entitlementService;
        this.quotaService = quotaService;
    }

    @Transactional
    public ConnectRequestResponse create(UUID internUserId, CreateConnectRequestRequest request) {
        entitlementService.requireActive(internUserId);
        RepresentativeDirectoryEntry representative =
                directoryService.getAvailableRepresentative(request.representativeId(), internUserId);

        quotaService.consumeStudentQuota(internUserId);
        quotaService.checkCompanyCapacity(representative.companyProfileId());

        PathConnectRequest saved = requestRepository.saveAndFlush(
                new PathConnectRequest(representative.representativeId(), internUserId, request.message()));

        return toResponse(saved, representative);
    }

    @Transactional(readOnly = true)
    public List<ConnectRequestResponse> listMine(UUID internUserId) {
        entitlementService.requireActive(internUserId);
        return requestRepository.findAllByInternUserIdOrderByCreatedAtDesc(internUserId).stream()
                .map(this::toResponseWithLookup)
                .toList();
    }

    @Transactional
    public ConnectRequestResponse withdraw(UUID internUserId, UUID requestId) {
        entitlementService.requireActive(internUserId);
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
