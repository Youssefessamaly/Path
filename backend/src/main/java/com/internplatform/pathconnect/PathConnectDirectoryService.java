package com.internplatform.pathconnect;

import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.subscription.EntitlementService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** PATH Plus-gated — the whole feature, not only submitting a request: a free student gets a
 *  static preview/upgrade prompt client-side (never real representative data) and 402 here if
 *  they call the API directly. Only ACTIVE representatives at companies with PATH Connect
 *  currently enabled are visible; a company that disables Connect, or revokes a representative,
 *  disappears from here immediately since this always reads live state rather than a cache. */
@Service
public class PathConnectDirectoryService {

    private final PathConnectCompanySettingsRepository settingsRepository;
    private final PathConnectRepresentativeRepository representativeRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final PathConnectBlockRepository blockRepository;
    private final EntitlementService entitlementService;

    public PathConnectDirectoryService(
            PathConnectCompanySettingsRepository settingsRepository,
            PathConnectRepresentativeRepository representativeRepository,
            CompanyProfileRepository companyProfileRepository,
            PathConnectBlockRepository blockRepository,
            EntitlementService entitlementService
    ) {
        this.settingsRepository = settingsRepository;
        this.representativeRepository = representativeRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.blockRepository = blockRepository;
        this.entitlementService = entitlementService;
    }

    @Transactional(readOnly = true)
    public List<RepresentativeDirectoryEntry> listAvailableRepresentatives(UUID internUserId) {
        entitlementService.requireActive(internUserId);
        List<PathConnectCompanySettings> enabledCompanies = settingsRepository.findAllByEnabledTrue();
        if (enabledCompanies.isEmpty()) {
            return List.of();
        }

        Map<UUID, String> companyNamesById = companyProfileRepository
                .findAllById(enabledCompanies.stream().map(PathConnectCompanySettings::getCompanyProfileId).toList())
                .stream()
                .collect(Collectors.toMap(CompanyProfile::getId, CompanyProfile::getCompanyName));

        return enabledCompanies.stream()
                .flatMap(settings -> representativeRepository
                        .findAllByCompanyProfileIdAndStatusOrderByCreatedAtDesc(
                                settings.getCompanyProfileId(), RepresentativeStatus.ACTIVE)
                        .stream())
                .filter(representative -> !blockRepository.existsByInternUserIdAndRepresentativeId(internUserId, representative.getId()))
                .map(representative -> new RepresentativeDirectoryEntry(
                        representative.getId(),
                        representative.getCompanyProfileId(),
                        companyNamesById.get(representative.getCompanyProfileId()),
                        representative.getDisplayName(),
                        representative.getTitle(),
                        representative.getBio()))
                .toList();
    }

    /** Also 404s a representative the caller has blocked — a block hides that representative
     *  from this exact student's view everywhere, not only the list endpoint. */
    @Transactional(readOnly = true)
    public RepresentativeDirectoryEntry getAvailableRepresentative(UUID representativeId, UUID internUserId) {
        entitlementService.requireActive(internUserId);
        PathConnectRepresentative representative = representativeRepository.findById(representativeId)
                .filter(rep -> rep.getStatus() == RepresentativeStatus.ACTIVE)
                .filter(rep -> settingsRepository.findByCompanyProfileId(rep.getCompanyProfileId())
                        .map(PathConnectCompanySettings::isEnabled).orElse(false))
                .filter(rep -> !blockRepository.existsByInternUserIdAndRepresentativeId(internUserId, rep.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Representative not available"));

        String companyName = companyProfileRepository.findById(representative.getCompanyProfileId())
                .map(CompanyProfile::getCompanyName).orElse(null);
        return new RepresentativeDirectoryEntry(
                representative.getId(), representative.getCompanyProfileId(), companyName,
                representative.getDisplayName(), representative.getTitle(), representative.getBio());
    }

    /** Unlike getAvailableRepresentative, never throws and never checks ACTIVE/enabled status —
     *  for enriching a student's own request history, where a request made to a representative
     *  since revoked (or whose company since disabled Connect) must still display who it was
     *  sent to. Returns null only if the representative row itself no longer exists. */
    @Transactional(readOnly = true)
    public RepresentativeDirectoryEntry getRepresentativeForDisplay(UUID representativeId) {
        return representativeRepository.findById(representativeId)
                .map(representative -> new RepresentativeDirectoryEntry(
                        representative.getId(),
                        representative.getCompanyProfileId(),
                        companyProfileRepository.findById(representative.getCompanyProfileId())
                                .map(CompanyProfile::getCompanyName).orElse(null),
                        representative.getDisplayName(),
                        representative.getTitle(),
                        representative.getBio()))
                .orElse(null);
    }
}
