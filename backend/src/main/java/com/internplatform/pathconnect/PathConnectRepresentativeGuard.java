package com.internplatform.pathconnect;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Two-tier resolution, same shape as CompanyAccessResolver itself: first confirm the caller is
 * an active, approved COMPANY member at all (requireActiveMember), then confirm they also have
 * an ACTIVE path_connect_representatives row. A rep whose company becomes unapproved, or whose
 * ats_company_members access is revoked, loses PATH Connect access through this same check —
 * there is deliberately no separate approval path for representative-only actions.
 */
@Component
public class PathConnectRepresentativeGuard {

    private final CompanyAccessResolver companyAccessResolver;
    private final PathConnectRepresentativeRepository representativeRepository;

    public PathConnectRepresentativeGuard(
            CompanyAccessResolver companyAccessResolver,
            PathConnectRepresentativeRepository representativeRepository
    ) {
        this.companyAccessResolver = companyAccessResolver;
        this.representativeRepository = representativeRepository;
    }

    public PathConnectRepresentative requireActiveRepresentative(UUID userId) {
        CompanyContext context = companyAccessResolver.requireActiveMember(userId);
        PathConnectRepresentative representative = representativeRepository.findByUserId(userId)
                .filter(rep -> rep.getStatus() == RepresentativeStatus.ACTIVE)
                .filter(rep -> rep.getCompanyProfileId().equals(context.companyProfileId()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "You are not an active PATH Connect representative"));
        return representative;
    }
}
