package com.internplatform.pathconnect;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.user.Role;
import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Only an existing, already-active COMPANY-role member of the inviting owner's OWN company can
 * be invited — PATH Connect never creates a user account, and never lets an owner reach across
 * into another company's roster. See PathConnectRepresentativeGuard for how representative-ness
 * is later checked at request time.
 */
@Service
public class RepresentativeInviteService {

    private final PathConnectRepresentativeRepository representativeRepository;
    private final CompanyAccessResolver companyAccessResolver;
    private final UserRepository userRepository;
    private final RepresentativeInviteEmailSender inviteEmailSender;

    public RepresentativeInviteService(
            PathConnectRepresentativeRepository representativeRepository,
            CompanyAccessResolver companyAccessResolver,
            UserRepository userRepository,
            RepresentativeInviteEmailSender inviteEmailSender
    ) {
        this.representativeRepository = representativeRepository;
        this.companyAccessResolver = companyAccessResolver;
        this.userRepository = userRepository;
        this.inviteEmailSender = inviteEmailSender;
    }

    @Transactional
    public RepresentativeResponse invite(UUID ownerUserId, RepresentativeInviteRequest request) {
        CompanyContext ownerContext = companyAccessResolver.requireOwner(ownerUserId);
        CompanyProfile companyProfile = companyAccessResolver.findCompanyProfile(ownerContext)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        User invitee = userRepository.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "No PATH company account found for that email"));
        if (invitee.getRole() != Role.COMPANY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That account is not a company account");
        }

        CompanyContext inviteeContext = companyAccessResolver.findActiveMember(invitee.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "That person must already be an active member of your company"));
        if (!inviteeContext.companyProfileId().equals(ownerContext.companyProfileId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That person belongs to a different company");
        }

        PathConnectRepresentative representative = representativeRepository.findByUserId(invitee.getId())
                .map(existing -> reinviteExisting(existing, ownerContext, ownerUserId, request))
                .orElseGet(() -> representativeRepository.saveAndFlush(new PathConnectRepresentative(
                        ownerContext.companyProfileId(), invitee.getId(), ownerUserId,
                        request.displayName(), request.title(), request.bio())));

        inviteEmailSender.sendInvite(invitee.getEmail(), companyProfile.getCompanyName());

        return toResponse(representative, invitee.getEmail());
    }

    private PathConnectRepresentative reinviteExisting(
            PathConnectRepresentative existing, CompanyContext ownerContext, UUID ownerUserId,
            RepresentativeInviteRequest request
    ) {
        if (!existing.getCompanyProfileId().equals(ownerContext.companyProfileId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "That person already has a PATH Connect record with a different company");
        }
        if (existing.getStatus() == RepresentativeStatus.ACTIVE || existing.getStatus() == RepresentativeStatus.INVITED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "That person is already invited or already a representative");
        }
        existing.reinvite(ownerUserId, request.displayName(), request.title(), request.bio());
        return representativeRepository.saveAndFlush(existing);
    }

    @Transactional(readOnly = true)
    public List<RepresentativeResponse> listForCompany(UUID ownerUserId) {
        CompanyContext ownerContext = companyAccessResolver.requireOwner(ownerUserId);
        return representativeRepository.findAllByCompanyProfileIdOrderByCreatedAtDesc(ownerContext.companyProfileId())
                .stream()
                .map(representative -> toResponse(representative, emailOf(representative.getUserId())))
                .toList();
    }

    @Transactional
    public RepresentativeResponse revoke(UUID ownerUserId, UUID representativeId) {
        CompanyContext ownerContext = companyAccessResolver.requireOwner(ownerUserId);
        PathConnectRepresentative representative = representativeRepository
                .findByIdAndCompanyProfileId(representativeId, ownerContext.companyProfileId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Representative not found"));

        representative.revoke(OffsetDateTime.now(ZoneOffset.UTC));
        PathConnectRepresentative saved = representativeRepository.saveAndFlush(representative);
        return toResponse(saved, emailOf(saved.getUserId()));
    }

    private String emailOf(UUID userId) {
        return userRepository.findById(userId).map(User::getEmail).orElse(null);
    }

    private RepresentativeResponse toResponse(PathConnectRepresentative representative, String email) {
        return new RepresentativeResponse(
                representative.getId(),
                representative.getCompanyProfileId(),
                representative.getUserId(),
                email,
                representative.getStatus(),
                representative.getDisplayName(),
                representative.getTitle(),
                representative.getBio(),
                representative.getAcceptedAt(),
                representative.getCreatedAt()
        );
    }
}
