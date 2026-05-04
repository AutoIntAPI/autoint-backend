// review all roles, permissions and tokens

package io.autoint.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.enums.UserStatus;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.DeleteUserRequest;
import io.autoint.model.dto.request.ListUsersParams;
import io.autoint.model.dto.request.SelfDeactivateRequest;
import io.autoint.model.dto.request.UpdateCurrentUserRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.UserPreferencesResponse;
import io.autoint.model.dto.response.UserProjectRoleResponse;
import io.autoint.model.dto.response.UserResponse;
import io.autoint.model.dto.response.UserSummaryResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.User;
import io.autoint.model.entity.UserPreferences;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.UserPreferencesRepository;
import io.autoint.repository.UserRepository;
import io.autoint.security.auth.SessionService;
import io.autoint.security.context.AuthorizationService;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final OrganizationRepository organizationRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final EmailService emailService;
    private final SessionService sessionService;
    private final AuthorizationService authorizationService;

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = findUserById(userId);
        return toUserResponse(user);
    }

    @Transactional
    public UserResponse updateCurrentUser(UUID userId, UpdateCurrentUserRequest request) {
        authorizationService.requireSelf(userId, userId);
        User user = findUserById(userId);

        if (request.getFirstName() != null && !request.getFirstName().isBlank()) {
            user.setFirstName(request.getFirstName().trim());
        }
        if (request.getLastName() != null && !request.getLastName().isBlank()) {
            user.setLastName(request.getLastName().trim());
        }
        if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(request.getAvatarUrl().trim());
        }
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            // review later email
            // if (userRepository.existsByEmail(request.getEmail().trim().toLowerCase())) {
            //     throw new UserAlreadyExistsException("A user with this email already exists.");
            // }
            user.setEmail(request.getEmail().trim().toLowerCase());
        }

        return toUserResponse(userRepository.save(user));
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

        return toPreferencesResponse(userPreferencesRepository.save(preferences));
    }

    @Transactional
    public MessageResponse selfDeactivate(UUID userId, SelfDeactivateRequest request) {
        authorizationService.requireSelf(userId, userId);
        User user = findUserById(userId);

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
        // REVIWE
        if (params.getSearch() != null && !params.getSearch().isBlank()) {
            users = userRepository.searchByNameOrEmail(orgId, params.getSearch().trim());
        } else if (params.getStatus() != null) {
            users = userRepository.findByOrganizationIdAndStatusOrderByCreatedAtDesc(orgId, params.getStatus());
        } else {
            users = userRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId);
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
    //     authorizationService.requireProjectRole(adminId, null, ProjectRole.ADMIN, ProjectRole.OWNER); 
        
    //     if (userRepository.existsByEmail(request.getEmail())) {
    //         throw new UserAlreadyExistsException("A user with this email already exists.");
    //     }

    //     User user = User.builder()
    //             .email(request.getEmail().trim().toLowerCase())
    //             .firstName(request.getFirstName().trim())
    //             .lastName(request.getLastName().trim())
    //             .roles(Set.of(UserRoleName.USER))
    //             .status(UserStatus.INVITED)
    //             .build();

    //     User saved = userRepository.save(user);
    //     userPreferencesRepository.save(UserPreferences.builder().userId(saved.getId()).build());

    //     // todo send invitation email with magic link to set password and activate account
    //     emailService.sendInvitationEmail(saved.getEmail(), "Pending auth module", null);

    //     return toUserResponse(saved);
    // }

    // @Transactional
    // public MessageResponse deactivateUser(UUID adminId, UUID targetUserId) {
    //     authorizationService.requireSelf(adminId, targetUserId);
    //     authorizationService.requireSameOrganization(adminId, targetUserId);
        
    //     User target = findUserById(targetUserId);
    //     target.setStatus(UserStatus.INACTIVE);
    //     userRepository.save(target);
    //     sessionService.revokeAllUserSessions(target.getId());
    //     emailService.sendAccountDeactivatedEmail(target.getEmail());

    //     return MessageResponse.builder().message("User deactivated successfully.").build();
    // }

    // @Transactional
    // public MessageResponse reactivateUser(UUID adminId, UUID targetUserId) {
    //     authorizationService.requireSelf(adminId, targetUserId);
    //     User target = findUserById(targetUserId);
        
    //     target.setStatus(UserStatus.ACTIVE);
    //     userRepository.save(target);
    //     emailService.sendAccountReactivatedEmail(target.getEmail());

    //     return MessageResponse.builder().message("User reactivated successfully.").build();
    // }

    @Transactional
    public void deleteUser(UUID adminId, UUID targetUserId, DeleteUserRequest request) {
        authorizationService.requireSelf(adminId, targetUserId);
        requireSameOrganization(adminId, targetUserId);
        
        User target = findUserById(targetUserId);

        if (!target.getEmail().equalsIgnoreCase(request.getConfirmEmail())) {
            throw new ForbiddenActionException("Email confirmation does not match the target user.");
        }

        sessionService.revokeAllUserSessions(target.getId());
        // ⚠️ REVIEW LATER: deleteUser triggers anonymize_audit_logs — coordinate with audit log module
        userRepository.delete(target);
    }

    public User findUserById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    private UserResponse toUserResponse(User user) {
        String organizationName = null;
        if (user.getOrganizationId() != null) {
            organizationName = organizationRepository.findById(user.getOrganizationId())
                    .map(Organization::getName)
                    .orElse(null);
        }

        UserPreferencesResponse preferences = userPreferencesRepository.findByUserId(user.getId())
                .map(this::toPreferencesResponse)
                .orElse(null);

        List<UserProjectRoleResponse> projectRoles = resolveProjectRoles(user.getId());

        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .roles(user.getRoles())
                .organizationId(user.getOrganizationId())
                .organizationName(organizationName)
                .avatarUrl(user.getAvatarUrl())
                .projectRoles(projectRoles)
//            .mfaEnabled(user.isMfaEnabled())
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
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .roles(user.getRoles())
                .status(user.getStatus())
                .projectRoles(projectRoles)
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private List<UserProjectRoleResponse> resolveProjectRoles(UUID userId) {
        return projectMemberRepository.findByUserId(userId).stream()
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
                .build();
    }

    private void requireSameOrganization(UUID userId1, UUID userId2) {
        // organizations not organization
        UUID orgId1 = userRepository.findById(userId1)
                .map(User::getOrganizationId)
                .orElseThrow(() -> new ForbiddenActionException("User not found: " + userId1));
        UUID orgId2 = userRepository.findById(userId2)
                .map(User::getOrganizationId)
                .orElseThrow(() -> new ForbiddenActionException("User not found: " + userId2));

        if (!orgId1.equals(orgId2)) {
            throw new ForbiddenActionException("Users do not belong to the same organization.");
        }
    }
}