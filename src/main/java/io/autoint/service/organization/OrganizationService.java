package io.autoint.service.organization;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.constant.OrgConstants;
import io.autoint.dto.organization.CreateOrganizationRequest;
import io.autoint.dto.organization.DeleteOrganizationRequest;
import io.autoint.dto.organization.OrgListParams;
import io.autoint.dto.organization.OrganizationDetailResponse;
import io.autoint.dto.organization.OrganizationSummaryResponse;
import io.autoint.dto.organization.UpdateOrganizationRequest;
import io.autoint.entity.Organization;
import io.autoint.entity.OrganizationMember;
import io.autoint.entity.User;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.UserStatus;
import io.autoint.event.OrganizationCreatedEvent;
import io.autoint.event.OrganizationUpdatedEvent;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.organization.OrganizationMemberRepository;
import io.autoint.repository.organization.OrganizationRepository;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.util.SlugUtils;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthorizationService authorizationService;

    @Transactional(readOnly = true)
    public List<OrganizationSummaryResponse> listMyOrganizations(UUID userId, OrgListParams params) {
        Comparator<Organization> comparator = buildComparator(params);
        LinkedHashSet<UUID> myOrgIds = new LinkedHashSet<>(organizationMemberRepository.findAllByUserId(userId)
                .stream()
                .map(m -> m.getOrganization().getId())
                .toList());
        myOrgIds.addAll(projectMemberRepository.findOrganizationIdsByUserId(userId));
        return organizationRepository.findAllById(myOrgIds)
                .stream()
                .filter(org -> matchesSearch(org, params))
                .sorted(comparator)
                .map(org -> toSummary(org, userId))
                .toList();
    }

    @Transactional
    public OrganizationDetailResponse createOrganization(UUID userId, CreateOrganizationRequest req) {
        String name = req.getName().trim();
        String slug = SlugUtils.generateSlug(name);
        checkOrganizationSlugUnique(userId, slug);

        Organization organization = Organization.builder()
                .name(name)
                .slug(slug)
                .description(trimToNull(req.getDescription()))
                .build();

        Organization savedOrg = organizationRepository.save(organization);

        // Auto-enroll creator as OWNER
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
        OrganizationMember ownerMember = OrganizationMember.builder()
                .organization(savedOrg)
                .user(creator)
                .role(OrganizationMemberRole.OWNER)
                .build();
        organizationMemberRepository.save(ownerMember);

        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for
        // future integrations.
        eventPublisher.publishEvent(new OrganizationCreatedEvent(savedOrg.getId(), savedOrg.getName(), userId));
        return toDetail(savedOrg);
    }

    @Transactional
    public void ensurePersonalOrganization(User user) {
        if (user == null
                || user.getId() == null
                || user.getStatus() != UserStatus.ACTIVE
                || !user.isEmailVerified()) {
            return;
        }

        if (!organizationMemberRepository.findAllByUserId(user.getId()).isEmpty()) {
            return;
        }

        String orgName = buildPersonalOrganizationName(user);
        String slug = SlugUtils.generateSlug(orgName);
        
        Organization organization = Organization.builder()
                .name(orgName)
                .slug(slug)
                .build();
        Organization savedOrg = organizationRepository.save(organization);

        OrganizationMember ownerMember = OrganizationMember.builder()
                .organization(savedOrg)
                .user(user)
                .role(OrganizationMemberRole.OWNER)
                .build();
        organizationMemberRepository.save(ownerMember);

        eventPublisher.publishEvent(new OrganizationCreatedEvent(savedOrg.getId(), savedOrg.getName(), user.getId()));
    }

    @Transactional(readOnly = true)
    public OrganizationDetailResponse getOrganization(UUID orgId, UUID userId) {
        Organization organization = findOrganization(orgId);
        // check if user is member of org
        authorizationService.requireRole(
                userId,
                orgId,
                OrganizationMemberRole.OWNER,
                OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.MEMBER);
        return toDetail(organization);
    }

    @Transactional
    public OrganizationDetailResponse updateOrganization(UUID orgId, UUID userId, UpdateOrganizationRequest req) {
        Organization organization = findOrganization(orgId);

        authorizationService.requireRole(
                userId,
                orgId,
                OrganizationMemberRole.OWNER,
                OrganizationMemberRole.ADMIN);

        if (req.getName() != null) {
            String newName = req.getName().trim();
            String newSlug = SlugUtils.generateSlug(newName);
            
            if (!newSlug.equals(organization.getSlug())) {
                checkOrganizationSlugUnique(userId, newSlug);
            }
            
            organization.setName(newName);
            organization.setSlug(newSlug);
        }
        if (req.getDescription() != null) {
            organization.setDescription(trimToNull(req.getDescription()));
        }

        Organization updated = organizationRepository.save(organization);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for
        // future integrations.
        eventPublisher.publishEvent(new OrganizationUpdatedEvent(updated.getId(), userId));
        return toDetail(updated);
    }

    @Transactional
    public void deleteOrganization(UUID orgId, UUID userId, DeleteOrganizationRequest req) {
        Organization organization = findOrganization(orgId);

        authorizationService.requireRole(userId, orgId, OrganizationMemberRole.OWNER);

        if (!organization.getName().equals(req.getConfirmOrganizationName().trim())) {
            throw new BadRequestException("Organization name confirmation does not match.");
        }
        UUID deletedOrgId = orgId;
        String deletedOrgName = req.getConfirmOrganizationName().trim();
        organizationRepository.delete(organization);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for
        // future integrations.
        // eventPublisher.publishEvent(new OrganizationDeletedEvent(
        // deletedOrgId,
        // deletedOrgName,
        // userId,
        // trimToNull(req.getReason())
        // ));
        // ⚠️ REVIEW LATER: async side effects (archive artifacts, remove webhooks) are
        // not implemented yet.
    }

    public Organization findOrganization(UUID orgId) {
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new NotFoundException("Organization not found: " + orgId));
    }

    private OrganizationSummaryResponse toSummary(Organization organization, UUID userId) {
        int memberCount = organizationMemberRepository.findAllByOrganizationId(organization.getId()).size();

        return OrganizationSummaryResponse.builder()
                .id(organization.getId())
                .name(organization.getName())
                .description(organization.getDescription())
                .memberCount(memberCount)
                .createdAt(organization.getCreatedAt())
                .build();
    }

    private OrganizationDetailResponse toDetail(Organization organization) {
        List<OrganizationMember> members = organizationMemberRepository.findAllByOrganizationId(organization.getId());
        int memberCount = members.size();
        UUID createdBy = members.stream()
                .filter(m -> m.getRole() == OrganizationMemberRole.OWNER)
                .map(m -> m.getUser().getId())
                .findFirst()
                .orElse(null);

        List<UUID> projectIds = projectRepository.findByOrganizationId(organization.getId())
                .stream()
                .map(p -> p.getId())
                .toList();

        return OrganizationDetailResponse.builder()
                .id(organization.getId())
                .name(organization.getName())
                .description(organization.getDescription())
                .memberCount(memberCount)
                .projectCount(projectIds.size())
                .projectIds(projectIds)
                .createdBy(createdBy)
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
        return Comparator.comparing(Organization::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .reversed();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String buildPersonalOrganizationName(User user) {
        String ownerName = trimToNull(user.getDisplayName());
        if (ownerName == null && user.getEmail() != null) {
            ownerName = user.getEmail().split("@", 2)[0];
        }
        if (ownerName == null) {
            ownerName = "Personal";
        }

        ownerName = ownerName.replaceAll("\\p{Cntrl}", "").trim();
        if (ownerName.isEmpty()) {
            ownerName = "Personal";
        }

        String suffix = "'s Organization";
        int maxOwnerLength = OrgConstants.MAX_NAME_LENGTH - suffix.length();
        if (ownerName.length() > maxOwnerLength) {
            ownerName = ownerName.substring(0, maxOwnerLength).trim();
        }
        return ownerName + suffix;
    }

    public void checkOrganizationSlugUnique(UUID userId, String slug) {
        if (slug == null || slug.isEmpty()) return;
        boolean exists = organizationMemberRepository.findAllByUserId(userId).stream()
                .map(m -> m.getOrganization().getSlug())
                .anyMatch(slug::equals);
        if (exists) {
            throw new BadRequestException("An organization with this name already exists for this user.");
        }
    }
}
