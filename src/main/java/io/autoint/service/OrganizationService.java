package io.autoint.service;

import io.autoint.enums.OrgMemberStatus;
import io.autoint.enums.OrgRole;
import io.autoint.event.OrganizationCreatedEvent;
import io.autoint.event.OrganizationDeletedEvent;
import io.autoint.event.OrganizationUpdatedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.NameMismatchException;
import io.autoint.exception.OrganizationNotFoundException;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.DeleteOrganizationRequest;
import io.autoint.model.dto.request.OrgListParams;
import io.autoint.model.dto.request.UpdateOrganizationRequest;
import io.autoint.model.dto.response.OrganizationDetailResponse;
import io.autoint.model.dto.response.OrganizationSummaryResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.OrganizationMembership;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMembershipRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.ProjectRepoRepository;
import io.autoint.repository.UserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final ProjectRepoRepository projectRepoRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public OrganizationService(OrganizationRepository organizationRepository,
                               OrganizationMembershipRepository organizationMembershipRepository,
                               ProjectRepoRepository projectRepoRepository,
                               UserRepository userRepository,
                               ApplicationEventPublisher eventPublisher) {
        this.organizationRepository = organizationRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.projectRepoRepository = projectRepoRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<OrganizationSummaryResponse> listMyOrganizations(UUID userId, OrgListParams params) {
        Comparator<Organization> comparator = buildComparator(params);
        return organizationRepository.findAllByMemberships_UserId(userId)
            .stream()
            .filter(org -> matchesSearch(org, params))
            .map(org -> new OrganizationWithMembership(org, findMembership(org.getId(), userId)))
            .filter(item -> params == null || params.getRole() == null || item.membership().getRole() == params.getRole())
            .sorted((a, b) -> comparator.compare(a.organization(), b.organization()))
            .map(item -> toSummary(item.organization(), item.membership()))
            .toList();
    }

    @Transactional
    public OrganizationDetailResponse createOrganization(UUID userId, CreateOrganizationRequest req) {
        Organization organization = Organization.builder()
            .name(req.getName().trim())
            .description(trimToNull(req.getDescription()))
            .createdBy(userId)
            .build();

        Organization savedOrg = organizationRepository.save(organization);
        User creator = findUser(userId);

        OrganizationMembership ownerMembership = OrganizationMembership.builder()
            .organization(savedOrg)
            .userId(userId)
            .email(creator.getEmail())
            .fullName(buildFullName(creator))
            .role(OrgRole.ORG_OWNER)
            .status(OrgMemberStatus.ACTIVE)
            .build();
        organizationMembershipRepository.save(ownerMembership);

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrganizationCreatedEvent(savedOrg.getId(), savedOrg.getName(), userId));
        return toDetail(savedOrg);
    }

    @Transactional(readOnly = true)
    public OrganizationDetailResponse getOrganization(UUID orgId, UUID userId) {
        Organization organization = findOrganization(orgId);
        assertIsOrgMember(orgId, userId);
        return toDetail(organization);
    }

    @Transactional
    public OrganizationDetailResponse updateOrganization(UUID orgId, UUID userId, UpdateOrganizationRequest req) {
        Organization organization = findOrganization(orgId);
        OrganizationMembership callerMembership = assertOrgAdminOrOwner(orgId, userId);

        if (req.getName() != null) {
            organization.setName(req.getName().trim());
        }
        if (req.getDescription() != null) {
            organization.setDescription(trimToNull(req.getDescription()));
        }

        Organization updated = organizationRepository.save(organization);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrganizationUpdatedEvent(updated.getId(), callerMembership.getUserId()));
        return toDetail(updated);
    }

    @Transactional
    public void deleteOrganization(UUID orgId, UUID userId, DeleteOrganizationRequest req) {
        Organization organization = findOrganization(orgId);
        OrganizationMembership callerMembership = assertOrgOwner(orgId, userId);

        if (!organization.getName().equals(req.getConfirmOrganizationName().trim())) {
            throw new NameMismatchException("Organization name confirmation does not match.");
        }

        organizationRepository.delete(organization);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrganizationDeletedEvent(
            organization.getId(),
            organization.getName(),
            callerMembership.getUserId(),
            trimToNull(req.getReason())
        ));
        // ⚠️ REVIEW LATER: async side effects (archive artifacts, remove webhooks) are not implemented yet.
    }

    private Organization findOrganization(UUID orgId) {
        return organizationRepository.findById(orgId)
            .orElseThrow(() -> new OrganizationNotFoundException("Organization not found: " + orgId));
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new io.autoint.exception.UserNotFoundException("User not found: " + userId));
    }

    private OrganizationMembership findMembership(UUID orgId, UUID userId) {
        return organizationMembershipRepository.findByOrganizationIdAndUserId(orgId, userId)
            .orElseThrow(() -> new ForbiddenActionException("You are not a member of this organization."));
    }

    private void assertIsOrgMember(UUID orgId, UUID userId) {
        if (!organizationMembershipRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not allowed to access this organization.");
        }
    }

    private OrganizationMembership assertOrgAdminOrOwner(UUID orgId, UUID userId) {
        OrganizationMembership membership = findMembership(orgId, userId);
        if (membership.getRole() != OrgRole.ORG_OWNER && membership.getRole() != OrgRole.ORG_ADMIN) {
            throw new ForbiddenActionException("Only organization owner or admin can perform this action.");
        }
        return membership;
    }

    private OrganizationMembership assertOrgOwner(UUID orgId, UUID userId) {
        OrganizationMembership membership = findMembership(orgId, userId);
        if (membership.getRole() != OrgRole.ORG_OWNER) {
            throw new ForbiddenActionException("Only organization owner can perform this action.");
        }
        return membership;
    }

    private OrganizationSummaryResponse toSummary(Organization organization, OrganizationMembership myMembership) {
        int memberCount = organizationMembershipRepository.findByOrganizationId(organization.getId()).size();
        int repositoryCount = (int) projectRepoRepository.countDistinctRepoByOrganizationId(organization.getId());

        return OrganizationSummaryResponse.builder()
            .id(organization.getId())
            .name(organization.getName())
            .description(organization.getDescription())
            .myRole(myMembership.getRole().name())
            .memberCount(memberCount)
            .repositoryCount(repositoryCount)
            .createdAt(organization.getCreatedAt())
            .build();
    }

    private OrganizationDetailResponse toDetail(Organization organization) {
        int memberCount = organizationMembershipRepository.findByOrganizationId(organization.getId()).size();
        int repositoryCount = (int) projectRepoRepository.countDistinctRepoByOrganizationId(organization.getId());

        return OrganizationDetailResponse.builder()
            .id(organization.getId())
            .name(organization.getName())
            .description(organization.getDescription())
            .memberCount(memberCount)
            .repositoryCount(repositoryCount)
            .createdBy(organization.getCreatedBy())
            .createdAt(organization.getCreatedAt())
            .updatedAt(organization.getUpdatedAt())
            .build();
    }

    private boolean matchesSearch(Organization organization, OrgListParams params) {
        if (params == null || params.getSearch() == null || params.getSearch().isBlank()) {
            return true;
        }
        String keyword = params.getSearch().trim().toLowerCase();
        String name = organization.getName() == null ? "" : organization.getName().toLowerCase();
        return name.contains(keyword);
    }

    private Comparator<Organization> buildComparator(OrgListParams params) {
        // Sorting is fixed: always order by creation date descending.
        Comparator<Organization> comparator = Comparator.comparing(Organization::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .reversed();
        return comparator;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }

    private record OrganizationWithMembership(Organization organization, OrganizationMembership membership) {
    }
}