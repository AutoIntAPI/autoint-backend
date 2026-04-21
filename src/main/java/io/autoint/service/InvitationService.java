// review all roles, permissions and tokens

package io.autoint.service;

import io.autoint.constant.UserConstants;
import io.autoint.enums.InvitationStatus;
import io.autoint.enums.UserRole;
import io.autoint.enums.UserStatus;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InvitationAlreadyExistsException;
import io.autoint.exception.InvitationExpiredException;
import io.autoint.exception.InvitationNotFoundException;
import io.autoint.exception.UserAlreadyExistsException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.AcceptInvitationRequest;
import io.autoint.model.dto.request.InviteUserRequest;
import io.autoint.model.dto.response.AcceptInvitationResponse;
import io.autoint.model.dto.response.InvitationDetailResponse;
import io.autoint.model.dto.response.InvitationResponse;
import io.autoint.model.dto.response.PagedResponse;
import io.autoint.model.entity.Invitation;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.User;
import io.autoint.model.entity.UserPreferences;
import io.autoint.repository.InvitationRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.UserPreferencesRepository;
import io.autoint.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final OrganizationRepository organizationRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final String invitationBaseUrl;

    public InvitationService(InvitationRepository invitationRepository,
                             UserRepository userRepository,
                             UserPreferencesRepository userPreferencesRepository,
                             OrganizationRepository organizationRepository,
                             EmailService emailService,
                             PasswordEncoder passwordEncoder,
                             @Value("${autoint.invitation.base-url:http://localhost:8080}") String invitationBaseUrl) {
        this.invitationRepository = invitationRepository;
        this.userRepository = userRepository;
        this.userPreferencesRepository = userPreferencesRepository;
        this.organizationRepository = organizationRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.invitationBaseUrl = invitationBaseUrl;
    }

    @Transactional
    public InvitationResponse inviteUser(UUID adminId, InviteUserRequest request) {
        User admin = findUser(adminId);
        assertCanManageInvitations(admin);

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new UserAlreadyExistsException("A user with this email already exists.");
        }
        if (invitationRepository.existsByEmailAndStatus(normalizedEmail, InvitationStatus.PENDING)) {
            throw new InvitationAlreadyExistsException("An active invitation already exists for this email.");
        }

        Invitation invitation = Invitation.builder()
            .email(normalizedEmail)
            .role(request.getRole())
            .organizationId(admin.getOrganizationId())
            .invitedByUserId(admin.getId())
            .customMessage(request.getCustomMessage())
            .status(InvitationStatus.PENDING)
            .token(UUID.randomUUID().toString())
            .expiresAt(LocalDateTime.now().plusDays(UserConstants.INVITATION_EXPIRY_DAYS))
            .build();

        Invitation saved = invitationRepository.save(invitation);
        emailService.sendInvitationEmail(saved.getEmail(), buildInvitationLink(saved), saved.getCustomMessage());
        return toInvitationResponse(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InvitationResponse> listPendingInvitations(UUID orgId, Pageable pageable) {
        Page<Invitation> page = invitationRepository.findByOrganizationIdAndStatus(
            orgId,
            InvitationStatus.PENDING,
            pageable
        );

        List<InvitationResponse> data = page.getContent().stream().map(this::toInvitationResponse).toList();
        return PagedResponse.of(data, page.getTotalElements(), page.getNumber(), page.getSize(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public InvitationDetailResponse getInvitationById(UUID invitationId) {
        Invitation invitation = findInvitation(invitationId);

        String organizationName = organizationRepository.findById(invitation.getOrganizationId())
            .map(Organization::getName)
            .orElse(null);

        return InvitationDetailResponse.builder()
            .id(invitation.getId())
            .email(invitation.getEmail())
            .role(invitation.getRole())
            .organizationName(organizationName)
            .invitedBy(resolveInvitedBy(invitation.getInvitedByUserId()))
            .expiresAt(invitation.getExpiresAt())
            .status(invitation.getStatus())
            .build();
    }

    @Transactional
    public void revokeInvitation(UUID adminId, UUID invitationId) {
        User admin = findUser(adminId);
        assertCanManageInvitations(admin);

        Invitation invitation = findInvitation(invitationId);
        assertSameOrganization(admin, invitation);

        invitation.setStatus(InvitationStatus.EXPIRED);
        invitationRepository.save(invitation);
    }

    @Transactional
    public InvitationResponse resendInvitation(UUID adminId, UUID invitationId) {
        User admin = findUser(adminId);
        assertCanManageInvitations(admin);

        Invitation invitation = findInvitation(invitationId);
        assertSameOrganization(admin, invitation);

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new InvitationExpiredException("Only pending invitations can be resent.");
        }

        invitation.setToken(UUID.randomUUID().toString());
        invitation.setExpiresAt(LocalDateTime.now().plusDays(UserConstants.INVITATION_EXPIRY_DAYS));

        Invitation saved = invitationRepository.save(invitation);
        emailService.sendInvitationEmail(saved.getEmail(), buildInvitationLink(saved), saved.getCustomMessage());
        return toInvitationResponse(saved);
    }

    @Transactional
    public AcceptInvitationResponse acceptInvitation(UUID invitationId, AcceptInvitationRequest request) {
        Invitation invitation = findInvitation(invitationId);

        if (!Boolean.TRUE.equals(request.getAcceptedTerms())) {
            throw new InvitationExpiredException("Terms must be accepted.");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING
            || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new InvitationExpiredException("Invitation is expired or already accepted.");
        }
        if (userRepository.existsByEmail(invitation.getEmail())) {
            throw new UserAlreadyExistsException("A user with this email already exists.");
        }

        User user = User.builder()
            .email(invitation.getEmail())
            .firstName(request.getFirstName().trim())
            .lastName(request.getLastName().trim())
            .passwordHash(passwordEncoder.encode(request.getPassword()))
            .role(invitation.getRole())
            .status(UserStatus.ACTIVE)
            .organizationId(invitation.getOrganizationId())
            .emailVerified(true)
            .build();

        User savedUser = userRepository.save(user);
        userPreferencesRepository.save(UserPreferences.builder().userId(savedUser.getId()).build());

        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(LocalDateTime.now());
        invitationRepository.save(invitation);

        return AcceptInvitationResponse.builder()
            .userId(savedUser.getId())
            // ⚠️ REVIEW LATER: acceptInvitation generates auth tokens — coordinate with auth module
            .accessToken("PENDING_AUTH_MODULE")
            .refreshToken("PENDING_AUTH_MODULE")
            .build();
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    private Invitation findInvitation(UUID invitationId) {
        return invitationRepository.findById(invitationId)
            .orElseThrow(() -> new InvitationNotFoundException("Invitation not found: " + invitationId));
    }

    private void assertCanManageInvitations(User user) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.ORG_OWNER) {
            throw new ForbiddenActionException("Only admins can manage invitations.");
        }
    }

    private void assertSameOrganization(User admin, Invitation invitation) {
        if (admin.getOrganizationId() == null || !admin.getOrganizationId().equals(invitation.getOrganizationId())) {
            throw new ForbiddenActionException("Cannot manage invitation from another organization.");
        }
    }

    private InvitationResponse toInvitationResponse(Invitation invitation) {
        return InvitationResponse.builder()
            .id(invitation.getId())
            .email(invitation.getEmail())
            .role(invitation.getRole())
            .invitedBy(resolveInvitedBy(invitation.getInvitedByUserId()))
            .createdAt(invitation.getCreatedAt())
            .expiresAt(invitation.getExpiresAt())
            .status(invitation.getStatus())
            .build();
    }

    private String resolveInvitedBy(UUID invitedByUserId) {
        if (invitedByUserId == null) {
            return null;
        }

        return userRepository.findById(invitedByUserId)
            .map(user -> user.getFirstName() + " " + user.getLastName())
            .orElse("Unknown user");
    }

    private String buildInvitationLink(Invitation invitation) {
        return invitationBaseUrl + "/users/invitations/" + invitation.getId() + "/accept?token=" + invitation.getToken();
    }
}
