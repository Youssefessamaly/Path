package com.internplatform.pathconnect;

import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/** Reporting and blocking are independent actions — a student may report without blocking, or
 *  block without ever filing a report. Both are student-safety actions scoped to the caller's
 *  own identity only; see PathConnectDirectoryService/PathConnectRequestService for how a
 *  block actually takes effect (hidden from that student's directory, request creation to a
 *  blocked representative rejected). PATH Plus-gated like the rest of PATH Connect — a free
 *  student has no representatives to report or block in the first place since the directory
 *  itself is gated, but every method here enforces it independently too, defense in depth. */
@Service
public class PathConnectSafetyService {

    private final PathConnectReportRepository reportRepository;
    private final PathConnectBlockRepository blockRepository;
    private final PathConnectRepresentativeRepository representativeRepository;
    private final PathConnectRequestRepository requestRepository;
    private final PathConnectDirectoryService directoryService;
    private final EntitlementService entitlementService;

    public PathConnectSafetyService(
            PathConnectReportRepository reportRepository,
            PathConnectBlockRepository blockRepository,
            PathConnectRepresentativeRepository representativeRepository,
            PathConnectRequestRepository requestRepository,
            PathConnectDirectoryService directoryService,
            EntitlementService entitlementService
    ) {
        this.reportRepository = reportRepository;
        this.blockRepository = blockRepository;
        this.representativeRepository = representativeRepository;
        this.requestRepository = requestRepository;
        this.directoryService = directoryService;
        this.entitlementService = entitlementService;
    }

    @Transactional
    public ReportResponse report(UUID internUserId, ReportRepresentativeRequest request) {
        entitlementService.requireActive(internUserId);
        if (!representativeRepository.existsById(request.representativeId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Representative not found");
        }
        if (request.requestId() != null) {
            PathConnectRequest relatedRequest = requestRepository
                    .findByIdAndInternUserId(request.requestId(), internUserId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request not found"));
            if (!relatedRequest.getRepresentativeId().equals(request.representativeId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That request was not sent to this representative");
            }
        }

        PathConnectReport saved = reportRepository.save(new PathConnectReport(
                internUserId, request.representativeId(), request.requestId(), request.reason(), request.details()));

        return new ReportResponse(saved.getId(), saved.getReportedRepresentativeId(), saved.getReason(),
                saved.getStatus(), saved.getCreatedAt());
    }

    /** Idempotent: blocking someone already blocked is a no-op success, not an error — a
     *  retried client request should never surface a confusing conflict for a safety action. */
    @Transactional
    public void block(UUID internUserId, UUID representativeId) {
        entitlementService.requireActive(internUserId);
        if (!representativeRepository.existsById(representativeId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Representative not found");
        }
        if (blockRepository.existsByInternUserIdAndRepresentativeId(internUserId, representativeId)) {
            return;
        }
        blockRepository.save(new PathConnectBlock(internUserId, representativeId));

        // "Silently fails any pending request between them" — withdraw rather than leave a
        // pending request the student can no longer see or act on sitting in the
        // representative's inbox forever.
        requestRepository.findByInternUserIdAndRepresentativeIdAndStatus(internUserId, representativeId, RequestStatus.PENDING)
                .ifPresent(pending -> {
                    pending.withdraw();
                    requestRepository.save(pending);
                });
    }

    @Transactional
    public void unblock(UUID internUserId, UUID representativeId) {
        entitlementService.requireActive(internUserId);
        PathConnectBlock block = blockRepository.findByInternUserIdAndRepresentativeId(internUserId, representativeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Block not found"));
        blockRepository.delete(block);
    }

    @Transactional(readOnly = true)
    public List<BlockResponse> listBlocks(UUID internUserId) {
        entitlementService.requireActive(internUserId);
        return blockRepository.findAllByInternUserIdOrderByCreatedAtDesc(internUserId).stream()
                .map(block -> {
                    RepresentativeDirectoryEntry representative =
                            directoryService.getRepresentativeForDisplay(block.getRepresentativeId());
                    return new BlockResponse(
                            block.getRepresentativeId(),
                            representative != null ? representative.companyName() : null,
                            representative != null ? representative.displayName() : null,
                            block.getCreatedAt());
                })
                .toList();
    }
}
