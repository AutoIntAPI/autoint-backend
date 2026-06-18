package io.autoint.service.invitation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.constant.UserConstants;
import io.autoint.enums.InvitationStatus;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.ConflictException;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.dto.invitation.InviteUserRequest;
import io.autoint.dto.invitation.AcceptInvitationResponse;
import io.autoint.dto.invitation.InvitationDetailResponse;
import io.autoint.dto.invitation.InvitationResponse;
import io.autoint.entity.Invitation;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectMember;
import io.autoint.entity.User;
import io.autoint.repository.invitation.InvitationRepository;
import io.autoint.repository.project.ProjectMemberRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.security.jwt.JwtService;
import io.autoint.service.integration.email.EmailService;

@Service
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;

    private final EmailService emailService;
    private final JwtService jwtService;
    private final AuthorizationService authorizationService;
    private final String invitationBaseUrl;

    public InvitationService(InvitationRepository invitationRepository,
                             UserRepository userRepository,
                             ProjectRepository projectRepository,
                             ProjectMemberRepository projectMemberRepository,

                             EmailService emailService,
                             JwtService jwtService,
                             AuthorizationService authorizationService,
                             @Value("${autoint.invitation.base-url:http://localhost:8080}") String invitationBaseUrl) {
        this.invitationRepository = invitationRepository;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;

        this.emailService = emailService;
        this.jwtService = jwtService;
        this.authorizationService = authorizationService;
        this.invitationBaseUrl = invitationBaseUrl;
    }

    @Transactional
    public InvitationResponse inviteUser(UUID callerId, UUID projectId, InviteUserRequest request) {
        authorizationService.requireRole(callerId, projectId,  ProjectRole.ADMIN, ProjectRole.OWNER);

        Project project = findProject(projectId);
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        // If user already exists in the system, check they aren't already a member
        userRepository.findByEmail(normalizedEmail).ifPresent(existingUser -> {
            if (projectMemberRepository.existsByProject_IdAndUser_Id(projectId, existingUser.getId())) {
                throw new ConflictException("This user is already a member of the project.");
            }
        });

        if (invitationRepository.existsByProjectIdAndEmailAndStatus(projectId, normalizedEmail, InvitationStatus.PENDING)) {
            throw new ConflictException("A pending invitation already exists for this email on this project.");
        }

        if (request.getProjectRole() == ProjectRole.OWNER) {
            throw new ForbiddenException("A project can only have one owner. Transfer ownership instead.");
        }

        // Generate JWT-signed invitation token
        UUID tempId = UUID.randomUUID(); // placeholder until we have the saved ID
        Invitation invitation = Invitation.builder()
            .email(normalizedEmail)
            .projectId(projectId)
            .organizationId(project.getOrganization().getId())
            .projectRole(request.getProjectRole())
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

    @Transactional(readOnly = true)
    public List<InvitationResponse> listPendingInvitations(UUID callerId, UUID projectId) {
        authorizationService.requireRole(callerId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER);
        return invitationRepository.findByProjectIdAndStatusOrderByCreatedAtDesc(projectId, InvitationStatus.PENDING)
            .stream()
            .map(this::toInvitationResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public InvitationDetailResponse getInvitationById(UUID callerId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        authorizationService.requireRole(callerId,  invitation.getProjectId(), ProjectRole.ADMIN, ProjectRole.OWNER);

        String projectName = projectRepository.findById(invitation.getProjectId())
            .map(Project::getName)
            .orElse(null);

        return InvitationDetailResponse.builder()
            .id(invitation.getId())
            .email(invitation.getEmail())
            .projectId(invitation.getProjectId())
            .projectName(projectName)
            .projectRole(invitation.getProjectRole())
            .invitedBy(resolveInvitedBy(invitation.getInvitedByUserId()))
            .createdAt(invitation.getCreatedAt())
            .expiresAt(invitation.getExpiresAt())
            .status(invitation.getStatus())
            .build();
    }

    @Transactional
    public void revokeInvitation(UUID callerId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        authorizationService.requireRole(callerId, invitation.getProjectId(), ProjectRole.ADMIN, ProjectRole.OWNER);

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Only pending invitations can be revoked.");
        }

        invitation.setStatus(InvitationStatus.EXPIRED);
        invitationRepository.save(invitation);
    }

    @Transactional
    public InvitationResponse resendInvitation(UUID callerId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        authorizationService.requireRole(callerId, invitation.getProjectId(), ProjectRole.ADMIN, ProjectRole.OWNER);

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

        String projectName = projectRepository.findById(invitation.getProjectId())
            .map(Project::getName)
            .orElse(null);

        return InvitationDetailResponse.builder()
            .id(invitation.getId())
            .email(invitation.getEmail())
            .projectId(invitation.getProjectId())
            .projectName(projectName)
            .projectRole(invitation.getProjectRole())
            .invitedBy(resolveInvitedBy(invitation.getInvitedByUserId()))
            .createdAt(invitation.getCreatedAt())
            .expiresAt(invitation.getExpiresAt())
            .status(invitation.getStatus())
            .build();
    }

    /**
     * Apply invitation — authenticated. Called after the user has logged in or registered.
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

        if (projectMemberRepository.existsByProject_IdAndUser_Id(invitation.getProjectId(), callerId)) {
            throw new ConflictException("You are already a member of this project.");
        }

        Project project = findProject(invitation.getProjectId());
        addProjectMember(project, caller, invitation.getProjectRole());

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

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
    }

    private Invitation findInvitation(UUID invitationId) {
        return invitationRepository.findById(invitationId)
            .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));
    }

    private InvitationResponse toInvitationResponse(Invitation invitation) {
        return InvitationResponse.builder()
            .id(invitation.getId())
            .email(invitation.getEmail())
            .projectId(invitation.getProjectId())
            .projectRole(invitation.getProjectRole())
            .invitedBy(resolveInvitedBy(invitation.getInvitedByUserId()))
            .createdAt(invitation.getCreatedAt())
            .expiresAt(invitation.getExpiresAt())
            .status(invitation.getStatus())
            .build();
    }

    private String resolveInvitedBy(UUID invitedByUserId) {
        if (invitedByUserId == null) return null;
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

    private String buildInvitationLink(Invitation invitation) {
        return invitationBaseUrl + "/api/invitations/" + invitation.getId() + "/validate?token=" + invitation.getToken();
    }
}
