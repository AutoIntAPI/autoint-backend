package io.autoint.service;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ConflictException;
import io.autoint.exception.NotFoundException;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;
import io.autoint.model.dto.response.OrganizationMemberResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.OrganizationMember;
import io.autoint.model.entity.User;
import io.autoint.model.mapper.OrganizationMemberMapper;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.UserRepository;
import io.autoint.security.context.AuthorizationService;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class OrganizationMemberService {

    private final OrganizationMemberRepository organizationMemberRepository;
    private final OrganizationService organizationService;
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final OrganizationMemberMapper organizationMemberMapper;

    // ─── List Members
    // ──────────────────────────────────────────────────────────────

    public List<OrganizationMemberResponse> listMembers(UUID organizationId, UUID callerId) {
        authorizationService.requireRole(
                callerId,
                organizationId,
                OrganizationMemberRole.OWNER,
                OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.MEMBER);

        return organizationMemberMapper.toResponseList(
                organizationMemberRepository.findAllByOrganizationId(organizationId));
    }

    // ─── Add Member ─────────────────────────────────────────────────────────────

    @Transactional
    public OrganizationMemberResponse addMember(UUID organizationId, UUID callerId,
            AddOrUpdateOrganizationMemberRequest request) {
        authorizationService.requireRole(
                callerId,
                organizationId,
                OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);

        // Resolve target user by email or username
        User targetUser = resolveUser(request);

        if (organizationMemberRepository
                .existsByOrganizationIdAndUserId(organizationId, targetUser.getId())) {
            throw new ConflictException("User is already a member of this organization");
        }

        Organization organization = organizationService.findOrganization(organizationId);
        User callerUser = userRepository.findById(callerId)
                .orElseThrow(() -> new NotFoundException("Caller user not found"));

        OrganizationMember member = OrganizationMember.builder()
                .organization(organization)
                .user(targetUser)
                .role(request.getRole())
                .invitedBy(callerUser)
                .build();

        member = organizationMemberRepository.save(member);

        return organizationMemberMapper
                .toResponse(member);
    }

    @Transactional
    public OrganizationMemberResponse updateMemberRole(UUID organizationId, UUID callerId,
            UUID targetUserId,
            AddOrUpdateOrganizationMemberRequest request) {
        authorizationService.requireRole(
                callerId,
                organizationId,
                OrganizationMemberRole.OWNER,
                OrganizationMemberRole.ADMIN);

        // OWNER cannot be assigned manually
        if (request.getRole() == OrganizationMemberRole.OWNER) {
            throw new BadRequestException("OWNER role cannot be assigned manually");
        }

        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserId(organizationId, targetUserId)
                .orElseThrow(() -> new NotFoundException("Member not found in this organization"));

        // Protect existing OWNER from being demoted by anyone
        if (member.getRole() == OrganizationMemberRole.OWNER) {
            throw new BadRequestException("OWNER role cannot be changed directly — use ownership transfer");
        }

        // apply action
        member.setRole(request.getRole());
        member = organizationMemberRepository.save(member);

        return organizationMemberMapper
                .toResponse(member);
    }

    @Transactional
    public void removeMember(UUID organizationId, UUID callerId, UUID targetUserId) {
        authorizationService.requireRole(
                callerId,
                organizationId,
                OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);

        // Cannot remove yourself
        if (callerId.equals(targetUserId)) {
            throw new BadRequestException("You cannot remove yourself from the organization");
        }

        OrganizationMember target = organizationMemberRepository
                .findByOrganizationIdAndUserId(organizationId, targetUserId)
                .orElseThrow(() -> new NotFoundException("Member not found in this organization"));

        // OWNER cannot be removed — must transfer ownership first
        if (target.getRole() == OrganizationMemberRole.OWNER) {
            throw new BadRequestException("OWNER cannot be removed — transfer ownership first");
        }

        // ADMIN cannot remove another ADMIN — only OWNER can
        if (target.getRole() == OrganizationMemberRole.ADMIN) {
            authorizationService.requireRole(
                    callerId,
                    organizationId,
                    OrganizationMemberRole.OWNER);
        }

        organizationMemberRepository.deleteByOrganizationIdAndUserId(organizationId, targetUserId);

        // TODO: cascade remove this user from all projects in this org
        // projectMemberService.removeFromAllProjectsInOrg(organizationId,
        // targetUserId);
    }

    @Transactional
    public List<OrganizationMemberResponse> transferOwnership(UUID organizationId, UUID callerId,
            UUID targetUserId) {
        authorizationService.requireRole(callerId, organizationId, OrganizationMemberRole.OWNER);

        if (callerId.equals(targetUserId)) {
            throw new BadRequestException("You are already the owner");
        }

        OrganizationMember currentOwner = organizationMemberRepository
                .findByOrganizationIdAndUserId(organizationId, callerId)
                .orElseThrow(() -> new NotFoundException("Current owner record not found"));

        OrganizationMember newOwner = organizationMemberRepository
                .findByOrganizationIdAndUserId(organizationId, targetUserId)
                .orElseThrow(() -> new NotFoundException("Target user is not a member of this organization"));

        currentOwner.setRole(OrganizationMemberRole.ADMIN);
        newOwner.setRole(OrganizationMemberRole.OWNER);

        currentOwner = organizationMemberRepository.save(currentOwner);
        newOwner = organizationMemberRepository.save(newOwner);

        return organizationMemberMapper.toResponseList(
                Arrays.asList(currentOwner, newOwner));
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    private User resolveUser(AddOrUpdateOrganizationMemberRequest request) {
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String normalizedEmail = request.getEmail().trim().toLowerCase();
            return userRepository.findByEmail(normalizedEmail)
                    .orElseThrow(() -> new NotFoundException("No user found with email: " + normalizedEmail));
        }
        String normalizedUsername = request.getUsername().trim().toLowerCase();
        return userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new NotFoundException("No user found with username: " + normalizedUsername));
    }

}