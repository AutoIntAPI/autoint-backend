package io.autoint.service;

import io.autoint.enums.OrgMemberStatus;
import io.autoint.enums.OrgRole;
import io.autoint.event.OrgMembershipRemovedEvent;
import io.autoint.event.OrgMembershipUpdatedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.MemberAlreadyInOrganizationException;
import io.autoint.exception.OrganizationMembershipNotFoundException;
import io.autoint.exception.OrganizationNotFoundException;
import io.autoint.model.dto.request.AddOrganizationMemberRequest;
import io.autoint.model.dto.request.MemberListParams;
import io.autoint.model.dto.request.UpdateOrganizationMemberRoleRequest;
import io.autoint.model.dto.response.OrganizationMemberResponse;
import io.autoint.model.dto.response.OrganizationMembershipResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.OrganizationMembership;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMembershipRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.UserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationMembershipService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public OrganizationMembershipService(OrganizationRepository organizationRepository,
                                         OrganizationMembershipRepository organizationMembershipRepository,
                                         UserRepository userRepository,
                                         ApplicationEventPublisher eventPublisher) {
        this.organizationRepository = organizationRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<OrganizationMemberResponse> listMembers(UUID orgId, UUID callerId, MemberListParams params) {
        assertOrganizationExists(orgId);
        assertOrgMember(orgId, callerId);

        return organizationMembershipRepository.findByOrganizationId(orgId)
            .stream()
            .filter(m -> params == null || params.getRole() == null || m.getRole() == params.getRole())
            .filter(m -> params == null || params.getStatus() == null || m.getStatus() == params.getStatus())
            .sorted(Comparator.comparing(OrganizationMembership::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
            .map(this::toMemberResponse)
            .toList();
    }

    @Transactional
    public OrganizationMembershipResponse addMember(UUID orgId, UUID callerId, AddOrganizationMemberRequest req) {
        Organization organization = assertOrganizationExists(orgId);
        assertOrgAdminOrOwner(orgId, callerId);

        String normalizedEmail = req.getEmail().trim().toLowerCase();
        User targetUser = userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new io.autoint.exception.UserNotFoundException("User not found by email: " + normalizedEmail));

        if (organizationMembershipRepository.existsByOrganizationIdAndUserId(orgId, targetUser.getId())) {
            throw new MemberAlreadyInOrganizationException("User is already a member of this organization.");
        }

        OrganizationMembership membership = OrganizationMembership.builder()
            .organization(organization)
            .userId(targetUser.getId())
            .email(normalizedEmail)
            .fullName(buildFullName(targetUser))
            .role(req.getRole())
            .status(OrgMemberStatus.INVITED)
            .build();

        OrganizationMembership saved = organizationMembershipRepository.save(membership);
        // ⚠️ REVIEW LATER: async email invitation strategy is not decided.
        return toMembershipResponse(saved);
    }

    @Transactional
    public OrganizationMembershipResponse updateMemberRole(UUID orgId,
                                                           UUID callerId,
                                                           UUID targetUserId,
                                                           UpdateOrganizationMemberRoleRequest req) {
        OrganizationMembership callerMembership = assertOrgAdminOrOwner(orgId, callerId);
        OrganizationMembership targetMembership = findMembership(orgId, targetUserId);

        if (callerId.equals(targetUserId)
            && callerMembership.getRole() == OrgRole.ORG_OWNER
            && req.getRole() != OrgRole.ORG_OWNER) {
            throw new ForbiddenActionException("Organization owner cannot downgrade their own role.");
        }

        targetMembership.setRole(req.getRole());
        OrganizationMembership saved = organizationMembershipRepository.save(targetMembership);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrgMembershipUpdatedEvent(orgId, targetUserId, saved.getRole()));
        return toMembershipResponse(saved);
    }

    @Transactional
    public void removeMember(UUID orgId, UUID callerId, UUID targetUserId) {
        assertOrgAdminOrOwner(orgId, callerId);
        OrganizationMembership targetMembership = findMembership(orgId, targetUserId);

        if (targetMembership.getRole() == OrgRole.ORG_OWNER) {
            long ownerCount = organizationMembershipRepository.findByOrganizationId(orgId)
                .stream()
                .filter(membership -> membership.getRole() == OrgRole.ORG_OWNER)
                .count();
            if (ownerCount <= 1) {
                throw new ForbiddenActionException("Cannot remove the last organization owner.");
            }
        }

        organizationMembershipRepository.delete(targetMembership);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrgMembershipRemovedEvent(orgId, targetUserId));
    }

    private Organization assertOrganizationExists(UUID orgId) {
        return organizationRepository.findById(orgId)
            .orElseThrow(() -> new OrganizationNotFoundException("Organization not found: " + orgId));
    }

    private void assertOrgMember(UUID orgId, UUID userId) {
        if (!organizationMembershipRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    private OrganizationMembership assertOrgAdminOrOwner(UUID orgId, UUID userId) {
        OrganizationMembership membership = findMembership(orgId, userId);
        if (membership.getRole() != OrgRole.ORG_OWNER && membership.getRole() != OrgRole.ORG_ADMIN) {
            throw new ForbiddenActionException("Only organization owner or admin can perform this action.");
        }
        return membership;
    }

    private OrganizationMembership findMembership(UUID orgId, UUID userId) {
        return organizationMembershipRepository.findByOrganizationIdAndUserId(orgId, userId)
            .orElseThrow(() -> new OrganizationMembershipNotFoundException(
                "Organization membership not found for user " + userId + " in organization " + orgId));
    }

    private OrganizationMemberResponse toMemberResponse(OrganizationMembership membership) {
        return OrganizationMemberResponse.builder()
            .userId(membership.getUserId())
            .email(membership.getEmail())
            .fullName(membership.getFullName())
            .role(membership.getRole().name())
            .status(membership.getStatus().name())
            .joinedAt(membership.getJoinedAt())
            .build();
    }

    private OrganizationMembershipResponse toMembershipResponse(OrganizationMembership membership) {
        return OrganizationMembershipResponse.builder()
            .membershipId(membership.getId())
            .organizationId(membership.getOrganization().getId())
            .userId(membership.getUserId())
            .email(membership.getEmail())
            .role(membership.getRole().name())
            .status(membership.getStatus().name())
            .build();
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }
}