package io.autoint.service;

import io.autoint.enums.OrgMemberStatus;
import io.autoint.enums.OrgRole;
import io.autoint.event.OrgMemberRemovedEvent;
import io.autoint.event.OrgMemberUpdatedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.MemberAlreadyInOrganizationException;
import io.autoint.exception.OrganizationMemberNotFoundException;
import io.autoint.exception.OrganizationNotFoundException;
import io.autoint.model.dto.request.AddOrganizationMemberRequest;
import io.autoint.model.dto.request.MemberListParams;
import io.autoint.model.dto.request.UpdateOrganizationMemberRoleRequest;
import io.autoint.model.dto.response.OrganizationMemberSummaryResponse;
import io.autoint.model.dto.response.OrganizationMemberActionResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.OrganizationMember;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.UserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationMemberService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public OrganizationMemberService(OrganizationRepository organizationRepository,
                                     OrganizationMemberRepository organizationMemberRepository,
                                     UserRepository userRepository,
                                     ApplicationEventPublisher eventPublisher) {
        this.organizationRepository = organizationRepository;
        this.organizationMemberRepository = organizationMemberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<OrganizationMemberSummaryResponse> listMembers(UUID orgId, UUID callerId, MemberListParams params) {
        assertOrganizationExists(orgId);
        assertOrgMember(orgId, callerId);

        return organizationMemberRepository.findByOrganizationId(orgId)
            .stream()
            .filter(m -> params == null || params.getRole() == null || m.getRole() == params.getRole())
            .filter(m -> params == null || params.getStatus() == null || m.getStatus() == params.getStatus())
            .sorted(Comparator.comparing(OrganizationMember::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
            .map(this::toMemberListResponse)
            .toList();
    }

    @Transactional
    public OrganizationMemberActionResponse addMember(UUID orgId, UUID callerId, AddOrganizationMemberRequest req) {
        Organization organization = assertOrganizationExists(orgId);
        assertOrgAdminOrOwner(orgId, callerId);

        String normalizedEmail = req.getEmail().trim().toLowerCase();
        User targetUser = userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new io.autoint.exception.UserNotFoundException("User not found by email: " + normalizedEmail));

        if (organizationMemberRepository.existsByOrganizationIdAndUserId(orgId, targetUser.getId())) {
            throw new MemberAlreadyInOrganizationException("User is already a member of this organization.");
        }

        if (req.getRole() == OrgRole.ORG_OWNER) {
            throw new ForbiddenActionException("An organization can only have one owner. Transfer ownership instead.");
        }

        OrganizationMember member = OrganizationMember.builder()
            .organization(organization)
            .userId(targetUser.getId())
            .email(normalizedEmail)
            .fullName(buildFullName(targetUser))
            .role(req.getRole())
            .status(OrgMemberStatus.INVITED)
            .build();

        OrganizationMember saved = organizationMemberRepository.save(member);
        // ⚠️ REVIEW LATER: async email invitation strategy is not decided.
        return toMemberResponse(saved);
    }

    @Transactional
    public OrganizationMemberActionResponse updateMemberRole(UUID orgId,
                                                             UUID callerId,
                                                             UUID targetUserId,
                                                             UpdateOrganizationMemberRoleRequest req) {
        OrganizationMember callerMember = assertOrgAdminOrOwner(orgId, callerId);
        OrganizationMember targetMember = findMember(orgId, targetUserId);

        if (req.getRole() == OrgRole.ORG_OWNER) {
            throw new ForbiddenActionException("Cannot promote a member to owner. An organization can only have one owner.");
        }

        if (callerId.equals(targetUserId)
            && callerMember.getRole() == OrgRole.ORG_OWNER
            && req.getRole() != OrgRole.ORG_OWNER) {
            throw new ForbiddenActionException("Organization owner cannot downgrade their own role.");
        }

        targetMember.setRole(req.getRole());
        OrganizationMember saved = organizationMemberRepository.save(targetMember);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrgMemberUpdatedEvent(orgId, targetUserId, saved.getRole()));
        return toMemberResponse(saved);
    }

    @Transactional
    public void removeMember(UUID orgId, UUID callerId, UUID targetUserId) {
        assertOrgAdminOrOwner(orgId, callerId);
        OrganizationMember targetMember = findMember(orgId, targetUserId);

        if (targetMember.getRole() == OrgRole.ORG_OWNER) {
            long ownerCount = organizationMemberRepository.findByOrganizationId(orgId)
                .stream()
                .filter(member -> member.getRole() == OrgRole.ORG_OWNER)
                .count();
            if (ownerCount <= 1) {
                throw new ForbiddenActionException("Cannot remove the last organization owner.");
            }
        }

        organizationMemberRepository.delete(targetMember);
        // ⚠️ REVIEW LATER: listeners are not implemented yet; event is published for future integrations.
        eventPublisher.publishEvent(new OrgMemberRemovedEvent(orgId, targetUserId));
    }

    private Organization assertOrganizationExists(UUID orgId) {
        return organizationRepository.findById(orgId)
            .orElseThrow(() -> new OrganizationNotFoundException("Organization not found: " + orgId));
    }

    private void assertOrgMember(UUID orgId, UUID userId) {
        if (!organizationMemberRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    private OrganizationMember assertOrgAdminOrOwner(UUID orgId, UUID userId) {
        OrganizationMember member = findMember(orgId, userId);
        if (member.getRole() != OrgRole.ORG_OWNER && member.getRole() != OrgRole.ORG_ADMIN) {
            throw new ForbiddenActionException("Only organization owner or admin can perform this action.");
        }
        return member;
    }

    private OrganizationMember findMember(UUID orgId, UUID userId) {
        return organizationMemberRepository.findByOrganizationIdAndUserId(orgId, userId)
            .orElseThrow(() -> new OrganizationMemberNotFoundException(
                "Organization member not found for user " + userId + " in organization " + orgId));
    }

    private OrganizationMemberSummaryResponse toMemberListResponse(OrganizationMember member) {
        return OrganizationMemberSummaryResponse.builder()
            .userId(member.getUserId())
            .email(member.getEmail())
            .fullName(member.getFullName())
            .role(member.getRole().name())
            .status(member.getStatus().name())
            .joinedAt(member.getJoinedAt())
            .build();
    }

    private OrganizationMemberActionResponse toMemberResponse(OrganizationMember member) {
        return OrganizationMemberActionResponse.builder()
            .memberId(member.getId())
            .organizationId(member.getOrganization().getId())
            .userId(member.getUserId())
            .email(member.getEmail())
            .role(member.getRole().name())
            .status(member.getStatus().name())
            .build();
    }

    private String buildFullName(User user) {
        String firstName = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String lastName = user.getLastName() == null ? "" : user.getLastName().trim();
        String fullName = (firstName + " " + lastName).trim();
        return fullName.isEmpty() ? null : fullName;
    }
}