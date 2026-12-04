package com.internplatform.pathconnect;

import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(CompanyConnectRequestService.class);

    private final PathConnectRequestRepository requestRepository;
    private final PathConnectRepresentativeGuard representativeGuard;
    private final InternProfileRepository internProfileRepository;
    private final UserRepository userRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final ConnectResponseEmailSender responseEmailSender;

    public CompanyConnectRequestService(
            PathConnectRequestRepository requestRepository,
            PathConnectRepresentativeGuard representativeGuard,
            InternProfileRepository internProfileRepository,
            UserRepository userRepository,
            CompanyProfileRepository companyProfileRepository,
            ConnectResponseEmailSender responseEmailSender
    ) {
        this.requestRepository = requestRepository;
        this.representativeGuard = representativeGuard;
        this.internProfileRepository = internProfileRepository;
        this.userRepository = userRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.responseEmailSender = responseEmailSender;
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
        PathConnectRequest saved = requestRepository.saveAndFlush(request);

        notifyInternOfResponse(saved, representative);

        return toResponse(saved);
    }

    /** Best-effort: the response itself is already saved by the time this runs, so a failed
     *  notification email must never roll back (or even fail) a successful respond() call —
     *  unlike RepresentativeInviteService's invite email, which is allowed to fail the whole
     *  request since nothing useful has happened yet at that point. */
    private void notifyInternOfResponse(PathConnectRequest request, PathConnectRepresentative representative) {
        try {
            String internEmail = userRepository.findById(request.getInternUserId()).map(User::getEmail).orElse(null);
            String companyName = companyProfileRepository.findById(representative.getCompanyProfileId())
                    .map(CompanyProfile::getCompanyName).orElse(null);
            if (internEmail != null) {
                responseEmailSender.sendResponseAvailable(internEmail, representative.getDisplayName(), companyName);
            }
        } catch (RuntimeException error) {
            log.warn("Failed to send PATH Connect response notification for request {}: {}",
                    request.getId(), error.getClass().getSimpleName());
        }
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
