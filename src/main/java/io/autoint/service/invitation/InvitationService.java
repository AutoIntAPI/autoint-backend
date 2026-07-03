package io.autoint.service.invitation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.constant.UserConstants;
import io.autoint.dto.invitation.AcceptInvitationResponse;
import io.autoint.dto.invitation.InvitationDetailResponse;
import io.autoint.dto.invitation.InvitationResponse;
import io.autoint.dto.invitation.InviteUserRequest;
import io.autoint.entity.Invitation;
import io.autoint.entity.Organization;
import io.autoint.entity.OrganizationMember;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.User;
import io.autoint.enums.InvitationStatus;
import io.autoint.enums.InvitationScope;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ConflictException;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.invitation.InvitationRepository;
import io.autoint.repository.organization.OrganizationMemberRepository;
import io.autoint.repository.organization.OrganizationRepository;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.security.jwt.JwtService;
import io.autoint.service.email.EmailService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;

    private final EmailService emailService;
    private final JwtService jwtService;
    private final AuthorizationService authorizationService;

    @Value("${autoint.invitation.base-url}")
    private String invitationBaseUrl;

    @Transactional
    public InvitationResponse inviteProjectUser(UUID callerId, UUID projectId, InviteUserRequest request) {
        authorizationService.requireRole(callerId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER);

        Project project = findProject(projectId);
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        ProjectRole projectRole = request.getProjectRole();

        if (projectRole == null) {
            throw new BadRequestException("Project role is required.");
        }

        // If user already exists in the system, check they aren't already a member
        userRepository.findByEmail(normalizedEmail).ifPresent(existingUser -> {
            if (organizationMemberRepository.existsByOrganizationIdAndUserId(project.getOrganization().getId(),
                    existingUser.getId())) {
                throw new ConflictException("This user already has access to all projects in the organization.");
            }
            if (projectMemberRepository.existsByProject_IdAndUser_Id(projectId, existingUser.getId())) {
                throw new ConflictException("This user is already a member of the project.");
            }
        });

        if (invitationRepository.existsByProjectIdAndEmailAndStatus(projectId, normalizedEmail,
                InvitationStatus.PENDING)) {
            throw new ConflictException("A pending invitation already exists for this email on this project.");
        }

        if (projectRole == ProjectRole.OWNER) {
            throw new ForbiddenException("A project can only have one owner. Transfer ownership instead.");
        }

        Invitation invitation = Invitation.builder()
                .email(normalizedEmail)
                .scope(InvitationScope.PROJECT)
                .projectId(projectId)
                .organizationId(project.getOrganization().getId())
                .projectRole(projectRole)
                .invitedByUserId(callerId)
                .customMessage(request.getCustomMessage())
                .status(InvitationStatus.PENDING)
                .token("pending") // temporary, replaced after save
                .expiresAt(LocalDateTime.now().plusDays(UserConstants.INVITATION_EXPIRY_DAYS))
                .build();

        Invitation saved = invitationRepository.save(invitation);

        // Now generate the real JWT with the actual invitation ID
        String token = jwtService.generateInvitationToken(saved.getId(), normalizedEmail);
        saved.setToken(token);
        saved = invitationRepository.save(saved);

        emailService.sendInvitationEmail(saved.getEmail(), buildInvitationLink(saved), saved.getCustomMessage());
        return toInvitationResponse(saved);
    }

    @Transactional
    public InvitationResponse inviteOrganizationUser(UUID callerId, UUID organizationId, InviteUserRequest request) {
        authorizationService.requireRole(callerId, organizationId, OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);

        Organization organization = findOrganization(organizationId);
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        OrganizationMemberRole organizationRole = request.getOrganizationRole();

        if (organizationRole == null) {
            throw new BadRequestException("Organization role is required.");
        }

        if (organizationRole == OrganizationMemberRole.OWNER) {
            throw new ForbiddenException("Organization owner can only be changed by ownership transfer.");
        }

        userRepository.findByEmail(normalizedEmail).ifPresent(existingUser -> {
            if (organizationMemberRepository.existsByOrganizationIdAndUserId(organizationId, existingUser.getId())) {
                throw new ConflictException("This user is already a member of the organization.");
            }
        });

        if (invitationRepository.existsByOrganizationIdAndProjectIdIsNullAndEmailAndStatus(organizationId,
                normalizedEmail, InvitationStatus.PENDING)) {
            throw new ConflictException("A pending invitation already exists for this email on this organization.");
        }

        Invitation invitation = Invitation.builder()
                .email(normalizedEmail)
                .scope(InvitationScope.ORGANIZATION)
                .organizationId(organization.getId())
                .organizationRole(organizationRole)
                .invitedByUserId(callerId)
                .customMessage(request.getCustomMessage())
                .status(InvitationStatus.PENDING)
                .token("pending")
                .expiresAt(LocalDateTime.now().plusDays(UserConstants.INVITATION_EXPIRY_DAYS))
                .build();

        Invitation saved = invitationRepository.save(invitation);
        saved.setToken(jwtService.generateInvitationToken(saved.getId(), normalizedEmail));
        saved = invitationRepository.save(saved);

        emailService.sendInvitationEmail(saved.getEmail(), buildInvitationLink(saved), saved.getCustomMessage());
        return toInvitationResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> listPendingInvitations(UUID callerId, UUID projectId) {
        authorizationService.requireRole(callerId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER);
        return invitationRepository.findByProjectIdAndStatusOrderByCreatedAtDesc(projectId, InvitationStatus.PENDING)
                .stream()
                .map(this::toInvitationResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> listPendingOrganizationInvitations(UUID callerId, UUID organizationId) {
        authorizationService.requireRole(callerId, organizationId, OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);
        return invitationRepository
                .findByOrganizationIdAndProjectIdIsNullAndStatusOrderByCreatedAtDesc(organizationId,
                        InvitationStatus.PENDING)
                .stream()
                .map(this::toInvitationResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public InvitationDetailResponse getProjectInvitationById(UUID callerId, UUID projectId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        assertProjectInvitation(invitation, projectId);
        authorizationService.requireRole(callerId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER);

        return toInvitationDetailResponse(invitation, true);
    }

    @Transactional(readOnly = true)
    public InvitationDetailResponse getOrganizationInvitationById(UUID callerId, UUID organizationId,
            UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        assertOrganizationInvitation(invitation, organizationId);
        authorizationService.requireRole(callerId, organizationId, OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);

        return toInvitationDetailResponse(invitation, true);
    }

    @Transactional
    public void revokeProjectInvitation(UUID callerId, UUID projectId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        assertProjectInvitation(invitation, projectId);
        authorizationService.requireRole(callerId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER);

        revokePendingInvitation(invitation);
    }

    @Transactional
    public void revokeOrganizationInvitation(UUID callerId, UUID organizationId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        assertOrganizationInvitation(invitation, organizationId);
        authorizationService.requireRole(callerId, organizationId, OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);

        revokePendingInvitation(invitation);
    }

    private void revokePendingInvitation(Invitation invitation) {
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Only pending invitations can be revoked.");
        }

        invitation.setStatus(InvitationStatus.EXPIRED);
        invitationRepository.save(invitation);
    }

    @Transactional
    public InvitationResponse resendProjectInvitation(UUID callerId, UUID projectId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        assertProjectInvitation(invitation, projectId);
        authorizationService.requireRole(callerId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER);

        return resendPendingInvitation(invitation);
    }

    @Transactional
    public InvitationResponse resendOrganizationInvitation(UUID callerId, UUID organizationId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        assertOrganizationInvitation(invitation, organizationId);
        authorizationService.requireRole(callerId, organizationId, OrganizationMemberRole.ADMIN,
                OrganizationMemberRole.OWNER);

        return resendPendingInvitation(invitation);
    }

    private InvitationResponse resendPendingInvitation(Invitation invitation) {
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Only pending invitations can be resent.");
        }

        // Rotate the token and extend expiry
        String newToken = jwtService.generateInvitationToken(invitation.getId(), invitation.getEmail());
        invitation.setToken(newToken);
        invitation.setExpiresAt(LocalDateTime.now().plusDays(UserConstants.INVITATION_EXPIRY_DAYS));

        Invitation saved = invitationRepository.save(invitation);
        emailService.sendInvitationEmail(saved.getEmail(), buildInvitationLink(saved), saved.getCustomMessage());
        return toInvitationResponse(saved);
    }

    /**
     * Validate invitation token — public, no auth required.
     * Returns invitation details so the frontend can decide whether to redirect
     * the user to login or register before applying the invitation.
     */
    @Transactional(readOnly = true)
    public InvitationDetailResponse validateInvitation(UUID invitationId, String token) {
        assertValidToken(token, invitationId);

        Invitation invitation = findInvitation(invitationId);
        assertPendingAndNotExpired(invitation);

        return toInvitationDetailResponse(invitation, false);
    }

    /**
     * Apply invitation — authenticated. Called after the user has logged in or
     * registered.
     * The logged-in user's email must match the invitation email.
     */
    @Transactional
    public AcceptInvitationResponse applyInvitation(UUID invitationId, String token, UUID callerId) {
        assertValidToken(token, invitationId);

        Invitation invitation = findInvitation(invitationId);
        assertPendingAndNotExpired(invitation);

        User caller = userRepository.findById(callerId)
                .orElseThrow(() -> new NotFoundException("User not found: " + callerId));

        if (!invitation.getEmail().equalsIgnoreCase(caller.getEmail())) {
            throw new ForbiddenException("This invitation was sent to a different email address.");
        }

        if (invitation.getScope() == InvitationScope.ORGANIZATION) {
            if (organizationMemberRepository.existsByOrganizationIdAndUserId(invitation.getOrganizationId(), callerId)) {
                throw new ConflictException("You are already a member of this organization.");
            }

            Organization organization = findOrganization(invitation.getOrganizationId());
            addOrganizationMember(organization, caller, invitation.getOrganizationRole(), invitation.getInvitedByUserId());
        } else {
            if (organizationMemberRepository.existsByOrganizationIdAndUserId(invitation.getOrganizationId(), callerId)) {
                throw new ConflictException("You already have access to all projects in this organization.");
            }
            if (projectMemberRepository.existsByProject_IdAndUser_Id(invitation.getProjectId(), callerId)) {
                throw new ConflictException("You are already a member of this project.");
            }

            Project project = findProject(invitation.getProjectId());
            addProjectMember(project, caller, invitation.getProjectRole());
        }

        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(LocalDateTime.now());
        invitationRepository.save(invitation);

        return AcceptInvitationResponse.builder()
                .userId(callerId)
                .build();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private void addProjectMember(Project project, User user, ProjectRole role) {
        ProjectMember member = ProjectMember.builder()
                .project(project)
                .user(user)
                .projectRole(role)
                .status(ProjectMemberStatus.ACTIVE)
                .build();
        projectMemberRepository.save(member);
    }

    private void addOrganizationMember(Organization organization, User user, OrganizationMemberRole role,
            UUID invitedByUserId) {
        User invitedBy = invitedByUserId == null
                ? null
                : userRepository.findById(invitedByUserId).orElse(null);
        OrganizationMember member = OrganizationMember.builder()
                .organization(organization)
                .user(user)
                .role(role)
                .invitedBy(invitedBy)
                .build();
        organizationMemberRepository.save(member);
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
    }

    private Organization findOrganization(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new NotFoundException("Organization not found: " + organizationId));
    }

    private Invitation findInvitation(UUID invitationId) {
        return invitationRepository.findById(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));
    }

    private InvitationResponse toInvitationResponse(Invitation invitation) {
        return InvitationResponse.builder()
                .id(invitation.getId())
                .email(invitation.getEmail())
                .scope(invitation.getScope())
                .organizationId(invitation.getOrganizationId())
                .organizationName(resolveOrganizationName(invitation.getOrganizationId()))
                .projectId(invitation.getProjectId())
                .projectName(resolveProjectName(invitation.getProjectId()))
                .projectRole(invitation.getProjectRole())
                .organizationRole(invitation.getOrganizationRole())
                .invitedBy(resolveInvitedBy(invitation.getInvitedByUserId()))
                .createdAt(invitation.getCreatedAt())
                .expiresAt(invitation.getExpiresAt())
                .status(invitation.getStatus())
                .build();
    }

    private InvitationDetailResponse toInvitationDetailResponse(Invitation invitation, boolean includeInvitedBy) {
        return InvitationDetailResponse.builder()
                .id(invitation.getId())
                .email(invitation.getEmail())
                .scope(invitation.getScope())
                .organizationId(invitation.getOrganizationId())
                .organizationName(resolveOrganizationName(invitation.getOrganizationId()))
                .projectId(invitation.getProjectId())
                .projectName(resolveProjectName(invitation.getProjectId()))
                .projectRole(invitation.getProjectRole())
                .organizationRole(invitation.getOrganizationRole())
                .invitedBy(includeInvitedBy ? resolveInvitedBy(invitation.getInvitedByUserId()) : null)
                .createdAt(invitation.getCreatedAt())
                .expiresAt(invitation.getExpiresAt())
                .status(invitation.getStatus())
                .build();
    }

    private String resolveOrganizationName(UUID organizationId) {
        if (organizationId == null) {
            return null;
        }
        return organizationRepository.findById(organizationId)
                .map(Organization::getName)
                .orElse(null);
    }

    private String resolveProjectName(UUID projectId) {
        if (projectId == null) {
            return null;
        }
        return projectRepository.findById(projectId)
                .map(Project::getName)
                .orElse(null);
    }

    private String resolveInvitedBy(UUID invitedByUserId) {
        if (invitedByUserId == null)
            return null;
        return userRepository.findById(invitedByUserId)
                .map(u -> u.getDisplayName() != null ? u.getDisplayName().trim() : u.getEmail())
                .orElse("Unknown user");
    }

    private void assertValidToken(String token, UUID invitationId) {
        if (!jwtService.isInvitationToken(token)) {
            throw new ForbiddenException("Invalid or malformed invitation token.");
        }
        UUID tokenInvitationId = jwtService.extractInvitationId(token);
        if (tokenInvitationId == null || !tokenInvitationId.equals(invitationId)) {
            throw new ForbiddenException("Invitation token does not match the invitation.");
        }
    }

    private void assertPendingAndNotExpired(Invitation invitation) {
        if (invitation.getStatus() != InvitationStatus.PENDING
                || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Invitation is expired or already accepted.");
        }
    }

    private void assertProjectInvitation(Invitation invitation, UUID projectId) {
        if (invitation.getScope() != InvitationScope.PROJECT || !projectId.equals(invitation.getProjectId())) {
            throw new NotFoundException("Invitation not found for this project.");
        }
    }

    private void assertOrganizationInvitation(Invitation invitation, UUID organizationId) {
        if (invitation.getScope() != InvitationScope.ORGANIZATION
                || !organizationId.equals(invitation.getOrganizationId())
                || invitation.getProjectId() != null) {
            throw new NotFoundException("Invitation not found for this organization.");
        }
    }

    private String buildInvitationLink(Invitation invitation) {
        String baseUrl = invitationBaseUrl.endsWith("/")
                ? invitationBaseUrl.substring(0, invitationBaseUrl.length() - 1)
                : invitationBaseUrl;
        return baseUrl + "/invitations/" + invitation.getId() + "/validate?token="
                + invitation.getToken();
    }
}
