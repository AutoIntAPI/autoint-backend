// review all roles, permissions and tokens

package io.autoint.service;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.enums.UserStatus;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.model.dto.request.DeleteUserRequest;
import io.autoint.model.dto.request.ListUsersParams;
import io.autoint.model.dto.request.SelfDeactivateRequest;
import io.autoint.model.dto.request.UpdateCurrentUserRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.OrganizationSummaryResponse;
import io.autoint.model.dto.response.UserPreferencesResponse;
import io.autoint.model.dto.response.UserProjectRoleResponse;
import io.autoint.model.dto.response.UserResponse;
import io.autoint.model.dto.response.UserSummaryResponse;
import io.autoint.model.entity.User;
import io.autoint.model.entity.UserPreferences;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.UserPreferencesRepository;
import io.autoint.repository.UserRepository;
import io.autoint.security.auth.SessionService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.security.jwt.JwtService;
import io.autoint.service.email.EmailService;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final EmailService emailService;
    private final SessionService sessionService;
    private final AuthorizationService authorizationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String baseUrl;

    public UserService(UserRepository userRepository,
                       UserPreferencesRepository userPreferencesRepository,
                       ProjectMemberRepository projectMemberRepository,
                       EmailService emailService,
                       SessionService sessionService,
                       AuthorizationService authorizationService,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       @Value("${autoint.invitation.base-url}") String baseUrl) {
        this.userRepository = userRepository;
        this.userPreferencesRepository = userPreferencesRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.emailService = emailService;
        this.sessionService = sessionService;
        this.authorizationService = authorizationService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        if(!baseUrl.contains("8080")){
            baseUrl = baseUrl+":8080";
        }
        this.baseUrl = baseUrl;
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = findUserById(userId);
        return toUserResponse(user);
    }

    @Transactional
    public UserResponse updateCurrentUser(UUID userId, UpdateCurrentUserRequest request) {
        authorizationService.requireSelf(userId, userId);
        User user = findUserById(userId);

        if (request.getDisplayName() != null && !request.getDisplayName().isBlank()) {
            user.setDisplayName(request.getDisplayName().trim());
        }
        if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(request.getAvatarUrl().trim());
        }
        boolean emailChanged = false;
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String newEmail = request.getEmail().trim().toLowerCase();
            if (!newEmail.equals(user.getEmail())) {
                user.setEmail(newEmail);
                user.setEmailVerified(false);
                emailChanged = true;
            }
        }

        User saved = userRepository.save(user);
        if (emailChanged) {
            sendVerificationEmail(saved.getId());
        }
        return toUserResponse(saved);
    }

    @Transactional
    public UserPreferencesResponse updateUserPreferences(UUID userId, UpdateUserPreferencesRequest request) {
        authorizationService.requireSelf(userId, userId);
        findUserById(userId);

        UserPreferences preferences = userPreferencesRepository.findByUserId(userId)
                .orElseGet(() -> UserPreferences.builder().userId(userId).build());

        if (request.getTheme() != null) {
            preferences.setTheme(request.getTheme());
        }
        if (request.getEmailNotifications() != null) {
            preferences.setEmailNotifications(request.getEmailNotifications());
        }
        if (request.getSlackNotifications() != null) {
            preferences.setSlackNotifications(request.getSlackNotifications());
        }
        if (request.getBreakingChangeAlerts() != null) {
            preferences.setBreakingChangeAlerts(request.getBreakingChangeAlerts());
        }
        if (request.getWeeklyDigest() != null) {
            preferences.setWeeklyDigest(request.getWeeklyDigest());
        }
        if (request.getSlackWebhookUrl() != null) {
            preferences.setSlackWebhookUrl(trimToNull(request.getSlackWebhookUrl()));
        }
        return toPreferencesResponse(userPreferencesRepository.save(preferences));
    }

    @Transactional
    public MessageResponse selfDeactivate(UUID userId, SelfDeactivateRequest request) {
        authorizationService.requireSelf(userId, userId);
        User user = findUserById(userId);

        if (!passwordEncoder.matches(request.getConfirmPassword(), user.getPassword())) {
            throw new BadRequestException("Incorrect password.");
        }

        user.setStatus(UserStatus.INACTIVE);
        userRepository.save(user);
        // review
        sessionService.revokeAllUserSessions(user.getId());
        emailService.sendAccountDeactivatedEmail(user.getEmail());

        return MessageResponse.builder().message("Your account has been deactivated.").build();
    }

    @Transactional(readOnly = true)
    public List<UserSummaryResponse> listUsers(UUID userId, UUID orgId, ListUsersParams params) {
        authorizationService.requireSelf(userId, userId);
        List<User> users;
        // REVIEW
        if (params.getSearch() != null && !params.getSearch().isBlank()) {
            users = userRepository.searchByOrganizationIdAndNameOrEmail(orgId, params.getSearch().trim());
        } else if (params.getStatus() != null) {
            users = userRepository.findByOrganizationIdAndStatus(orgId, params.getStatus());
        } else {
            users = userRepository.findByOrganizationId(orgId);
        }

        return users.stream().map(this::toSummaryResponse).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID requesterId, UUID targetUserId) {
        authorizationService.requireSelf(requesterId, targetUserId);

        User target = findUserById(targetUserId);

        return toUserResponse(target);
    }

    // @Transactional
    // public UserResponse createUser(UUID adminId, CreateUserRequest request) {
    // authorizationService.requireProjectRole(adminId, null, ProjectRole.ADMIN,
    // ProjectRole.OWNER);

    // if (userRepository.existsByEmail(request.getEmail())) {
    // throw new UserAlreadyExistsException("A user with this email already
    // exists.");
    // }

    // User user = User.builder()
    // .email(request.getEmail().trim().toLowerCase())
    // .displayName(request.getDisplayName().trim())
    // .roles(Set.of(UserRoleName.USER))
    // .status(UserStatus.INVITED)
    // .build();

    // User saved = userRepository.save(user);
    // userPreferencesRepository.save(UserPreferences.builder().userId(saved.getId()).build());

    // // todo send invitation email with magic link to set password and activate
    // account
    // emailService.sendInvitationEmail(saved.getEmail(), "Pending auth module",
    // null);

    // return toUserResponse(saved);
    // }

    // @Transactional
    // public MessageResponse deactivateUser(UUID adminId, UUID targetUserId) {
    // authorizationService.requireSelf(adminId, targetUserId);
    // authorizationService.requireSameOrganization(adminId, targetUserId);

    // User target = findUserById(targetUserId);
    // target.setStatus(UserStatus.INACTIVE);
    // userRepository.save(target);
    // sessionService.revokeAllUserSessions(target.getId());
    // emailService.sendAccountDeactivatedEmail(target.getEmail());

    // return MessageResponse.builder().message("User deactivated
    // successfully.").build();
    // }

    // @Transactional
    // public MessageResponse reactivateUser(UUID adminId, UUID targetUserId) {
    // authorizationService.requireSelf(adminId, targetUserId);
    // User target = findUserById(targetUserId);

    // target.setStatus(UserStatus.ACTIVE);
    // userRepository.save(target);
    // emailService.sendAccountReactivatedEmail(target.getEmail());

    // return MessageResponse.builder().message("User reactivated
    // successfully.").build();
    // }

    @Transactional
    public void deleteUser(UUID adminId, UUID targetUserId, DeleteUserRequest request) {
        authorizationService.requireSelf(adminId, targetUserId);

        User target = findUserById(targetUserId);

        if (!target.getEmail().equalsIgnoreCase(request.getConfirmEmail())) {
            throw new ForbiddenException("Email confirmation does not match the target user.");
        }

        sessionService.revokeAllUserSessions(target.getId());
        // ⚠️ REVIEW LATER: deleteUser triggers anonymize_audit_logs — coordinate with
        // audit log module
        userRepository.delete(target);
    }

    public void sendVerificationEmail(UUID userId) {
        User user = findUserById(userId);
        String email = user.getEmail();
        if (email == null || email.isBlank()) {
            throw new BadRequestException("No email address set on this account.");
        }
        String token = jwtService.generateEmailVerificationToken(userId, email);
        String link = baseUrl + "/api/auth/verify-email?token=" + token;
        emailService.sendEmailVerificationEmail(email, link);
    }

    public User findUserById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
    }

    private UserResponse toUserResponse(User user) {
        List<OrganizationSummaryResponse> organizations = user.getOrganizations().stream()
                .map(org -> OrganizationSummaryResponse.builder()
                        .id(org.getId())
                        .name(org.getName())
                        .description(org.getDescription())
                        .build())
                .toList();

        UserPreferencesResponse preferences = userPreferencesRepository.findByUserId(user.getId())
                .map(this::toPreferencesResponse)
                .orElse(null);

        List<UserProjectRoleResponse> projectRoles = resolveProjectRoles(user.getId());

        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .roles(user.getRoles())
                .organizations(organizations)
                .avatarUrl(user.getAvatarUrl())
                .projectRoles(projectRoles)
                .emailVerified(user.isEmailVerified())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .preferences(preferences)
                .build();
    }

    private UserSummaryResponse toSummaryResponse(User user) {
        List<UserProjectRoleResponse> projectRoles = resolveProjectRoles(user.getId());
        return UserSummaryResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .roles(user.getRoles())
                .status(user.getStatus())
                .projectRoles(projectRoles)
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private List<UserProjectRoleResponse> resolveProjectRoles(UUID userId) {
        return projectMemberRepository.findByUser_Id(userId).stream()
                .map(member -> UserProjectRoleResponse.builder()
                        .projectId(member.getProject().getId())
                        .projectName(member.getProject().getName())
                        .organizationId(member.getProject().getOrganization().getId())
                        .projectRole(member.getProjectRole())
                        .build())
                .toList();
    }

    private UserPreferencesResponse toPreferencesResponse(UserPreferences preferences) {
        return UserPreferencesResponse.builder()
                .theme(preferences.getTheme())
                .emailNotifications(preferences.isEmailNotifications())
                .slackNotifications(preferences.isSlackNotifications())
                .breakingChangeAlerts(preferences.isBreakingChangeAlerts())
                .weeklyDigest(preferences.isWeeklyDigest())
                .slackWebhookUrl(preferences.getSlackWebhookUrl())
                .build();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
