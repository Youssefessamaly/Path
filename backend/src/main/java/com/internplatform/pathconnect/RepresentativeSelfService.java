package com.internplatform.pathconnect;

import com.internplatform.user.User;
import com.internplatform.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Accepting/declining your own invitation needs no company-owner or approval gate — it is the
 *  invited person acting on their own record, identified by their own JWT subject. */
@Service
public class RepresentativeSelfService {

    private final PathConnectRepresentativeRepository representativeRepository;
    private final UserRepository userRepository;

    public RepresentativeSelfService(
            PathConnectRepresentativeRepository representativeRepository,
            UserRepository userRepository
    ) {
        this.representativeRepository = representativeRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public RepresentativeResponse getMine(UUID userId) {
        return toResponse(findOwnRecord(userId));
    }

    @Transactional
    public RepresentativeResponse accept(UUID userId) {
        PathConnectRepresentative representative = findOwnRecord(userId);
        if (representative.getStatus() != RepresentativeStatus.INVITED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This invitation is no longer pending");
        }
        representative.accept(OffsetDateTime.now(ZoneOffset.UTC));
        return toResponse(representativeRepository.saveAndFlush(representative));
    }

    @Transactional
    public RepresentativeResponse decline(UUID userId) {
        PathConnectRepresentative representative = findOwnRecord(userId);
        if (representative.getStatus() != RepresentativeStatus.INVITED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This invitation is no longer pending");
        }
        representative.decline();
        return toResponse(representativeRepository.saveAndFlush(representative));
    }

    private PathConnectRepresentative findOwnRecord(UUID userId) {
        return representativeRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "No PATH Connect representative record for this account"));
    }

    private RepresentativeResponse toResponse(PathConnectRepresentative representative) {
        String email = userRepository.findById(representative.getUserId()).map(User::getEmail).orElse(null);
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
