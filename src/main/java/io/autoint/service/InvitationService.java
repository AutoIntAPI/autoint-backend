package io.autoint.service;

import io.autoint.constant.UserConstants;
import io.autoint.enums.InvitationStatus;
import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InvitationAlreadyExistsException;
import io.autoint.exception.InvitationExpiredException;
import io.autoint.exception.InvitationNotFoundException;
import io.autoint.exception.MemberAlreadyInProjectException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.InviteUserRequest;
import io.autoint.model.dto.response.AcceptInvitationResponse;
import io.autoint.model.dto.response.InvitationDetailResponse;
import io.autoint.model.dto.response.InvitationResponse;
import io.autoint.model.entity.Invitation;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectMember;
import io.autoint.model.entity.User;
import io.autoint.repository.InvitationRepository;

import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.UserRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.security.jwt.JwtService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        authorizationService.requireProjectRole(projectId, callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);

        Project project = findProject(projectId);
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        // If user already exists in the system, check they aren't already a member
        userRepository.findByEmail(normalizedEmail).ifPresent(existingUser -> {
            if (projectMemberRepository.existsByProjectIdAndUserId(projectId, existingUser.getId())) {
                throw new MemberAlreadyInProjectException("This user is already a member of the project.");
            }
        });

        if (invitationRepository.existsByProjectIdAndEmailAndStatus(projectId, normalizedEmail, InvitationStatus.PENDING)) {
            throw new InvitationAlreadyExistsException("A pending invitation already exists for this email on this project.");
        }

        if (request.getProjectRole() == ProjectRole.PROJECT_OWNER) {
            throw new ForbiddenActionException("A project can only have one owner. Transfer ownership instead.");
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
        authorizationService.requireProjectRole(projectId, callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);
        return invitationRepository.findByProjectIdAndStatusOrderByCreatedAtDesc(projectId, InvitationStatus.PENDING)
            .stream()
            .map(this::toInvitationResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public InvitationDetailResponse getInvitationById(UUID callerId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        authorizationService.requireProjectRole(invitation.getProjectId(), callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);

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
        authorizationService.requireProjectRole(invitation.getProjectId(), callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new InvitationExpiredException("Only pending invitations can be revoked.");
        }

        invitation.setStatus(InvitationStatus.EXPIRED);
        invitationRepository.save(invitation);
    }

    @Transactional
    public InvitationResponse resendInvitation(UUID callerId, UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);
        authorizationService.requireProjectRole(invitation.getProjectId(), callerId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new InvitationExpiredException("Only pending invitations can be resent.");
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
            .orElseThrow(() -> new UserNotFoundException("User not found: " + callerId));

        if (!invitation.getEmail().equalsIgnoreCase(caller.getEmail())) {
            throw new ForbiddenActionException("This invitation was sent to a different email address.");
        }

        if (projectMemberRepository.existsByProjectIdAndUserId(invitation.getProjectId(), callerId)) {
            throw new MemberAlreadyInProjectException("You are already a member of this project.");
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
            .userId(user.getId())
            .email(user.getEmail())
            .fullName(buildFullName(user))
            .projectRole(role)
            .status(ProjectMemberStatus.ACTIVE)
            .build();
        projectMemberRepository.save(member);
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private Invitation findInvitation(UUID invitationId) {
        return invitationRepository.findById(invitationId)
            .orElseThrow(() -> new InvitationNotFoundException("Invitation not found: " + invitationId));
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
            .map(u -> (u.getFirstName() + " " + u.getLastName()).trim())
            .orElse("Unknown user");
    }

    private void assertValidToken(String token, UUID invitationId) {
        if (!jwtService.isInvitationToken(token)) {
            throw new ForbiddenActionException("Invalid or malformed invitation token.");
        }
        UUID tokenInvitationId = jwtService.extractInvitationId(token);
        if (tokenInvitationId == null || !tokenInvitationId.equals(invitationId)) {
            throw new ForbiddenActionException("Invitation token does not match the invitation.");
        }
    }

    private void assertPendingAndNotExpired(Invitation invitation) {
        if (invitation.getStatus() != InvitationStatus.PENDING
                || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new InvitationExpiredException("Invitation is expired or already accepted.");
        }
    }

    private String buildInvitationLink(Invitation invitation) {
        return invitationBaseUrl + "/invitations/" + invitation.getId() + "/validate?token=" + invitation.getToken();
    }

    private String buildFullName(User user) {
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        String full = (first + " " + last).trim();
        return full.isEmpty() ? null : full;
    }
}
