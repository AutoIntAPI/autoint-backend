// review all roles, permissions and tokens

package io.autoint.service;

import io.autoint.constant.UserConstants;
import io.autoint.enums.UserRole;
import io.autoint.enums.UserStatus;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InvalidPasswordException;
import io.autoint.exception.UserAlreadyExistsException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.CreateUserRequest;
import io.autoint.model.dto.request.DeleteUserRequest;
import io.autoint.model.dto.request.ListUsersParams;
import io.autoint.model.dto.request.SelfDeactivateRequest;
import io.autoint.model.dto.request.UpdateCurrentUserRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;
import io.autoint.model.dto.request.UpdateUserRequest;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.PagedResponse;
import io.autoint.model.dto.response.UserPreferencesResponse;
import io.autoint.model.dto.response.UserResponse;
import io.autoint.model.dto.response.UserSummaryResponse;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.User;
import io.autoint.model.entity.UserPreferences;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.UserPreferencesRepository;
import io.autoint.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SessionService sessionService;

    public UserService(UserRepository userRepository,
                       UserPreferencesRepository userPreferencesRepository,
                       OrganizationRepository organizationRepository,
                       PasswordEncoder passwordEncoder,
                       EmailService emailService,
                       SessionService sessionService) {
        this.userRepository = userRepository;
        this.userPreferencesRepository = userPreferencesRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.sessionService = sessionService;
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = findUserById(userId);
        return toUserResponse(user);
    }

    @Transactional
    public UserResponse updateCurrentUser(UUID userId, UpdateCurrentUserRequest request) {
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

        return toUserResponse(userRepository.save(user));
    }

    @Transactional
    public UserPreferencesResponse updateUserPreferences(UUID userId, UpdateUserPreferencesRequest request) {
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
        User user = findUserById(userId);

        if (!passwordEncoder.matches(request.getConfirmPassword(), user.getPasswordHash())) {
            throw new InvalidPasswordException("Password confirmation does not match.");
        }

        user.setStatus(UserStatus.INACTIVE);
        userRepository.save(user);
        sessionService.revokeAllUserSessions(user.getId());
        emailService.sendAccountDeactivatedEmail(user.getEmail());

        return MessageResponse.builder().message("Your account has been deactivated.").build();
    }

    @Transactional(readOnly = true)
    public PagedResponse<UserSummaryResponse> listUsers(UUID orgId, ListUsersParams params) {
        int page = params.getPage() == null ? 0 : Math.max(params.getPage(), 0);
        int pageSize = params.getPageSize() == null
            ? UserConstants.DEFAULT_PAGE_SIZE
            : Math.min(Math.max(params.getPageSize(), 1), UserConstants.MAX_PAGE_SIZE);

        Pageable pageable = PageRequest.of(page, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<User> users;
        if (params.getSearch() != null && !params.getSearch().isBlank()) {
            users = userRepository.searchByNameOrEmail(orgId, params.getSearch().trim(), pageable);
        } else if (params.getStatus() != null) {
            users = userRepository.findByOrganizationIdAndStatus(orgId, params.getStatus(), pageable);
        } else {
            users = userRepository.findByOrganizationId(orgId, pageable);
        }

        List<UserSummaryResponse> data = users.getContent().stream().map(this::toSummaryResponse).toList();
        return PagedResponse.of(data, users.getTotalElements(), users.getNumber(), users.getSize(), users.getTotalPages());
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID requesterId, UUID targetUserId) {
        User requester = findUserById(requesterId);
        User target = findUserById(targetUserId);

        if (!requester.getId().equals(target.getId()) && !isAdmin(requester)) {
            throw new ForbiddenActionException("You are not allowed to view this user.");
        }

        return toUserResponse(target);
    }

    @Transactional
    public UserResponse createUser(UUID adminId, CreateUserRequest request) {
        User admin = findUserById(adminId);
        assertCanManageUsers(admin);

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new UserAlreadyExistsException("A user with this email already exists.");
        }

        User user = User.builder()
            .email(request.getEmail().trim().toLowerCase())
            .firstName(request.getFirstName().trim())
            .lastName(request.getLastName().trim())
            .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
            .role(request.getRole())
            .status(Boolean.TRUE.equals(request.getSendInvitation()) ? UserStatus.INVITED : UserStatus.ACTIVE)
            .organizationId(admin.getOrganizationId())
            .build();

        User saved = userRepository.save(user);
        userPreferencesRepository.save(UserPreferences.builder().userId(saved.getId()).build());

        if (Boolean.TRUE.equals(request.getSendInvitation())) {
            emailService.sendInvitationEmail(saved.getEmail(), "Pending auth module", null);
        } else {
            emailService.sendWelcomeEmail(saved.getEmail(), saved.getFirstName());
        }

        return toUserResponse(saved);
    }

    @Transactional
    public UserResponse updateUser(UUID adminId, UUID targetUserId, UpdateUserRequest request) {
        User admin = findUserById(adminId);
        assertCanManageUsers(admin);

        User target = findUserById(targetUserId);
        if (!isSameOrganization(admin, target)) {
            throw new ForbiddenActionException("Cannot update user from another organization.");
        }

        UserRole oldRole = target.getRole();

        if (request.getFirstName() != null && !request.getFirstName().isBlank()) {
            target.setFirstName(request.getFirstName().trim());
        }
        if (request.getLastName() != null && !request.getLastName().isBlank()) {
            target.setLastName(request.getLastName().trim());
        }
        if (request.getRole() != null) {
            target.setRole(request.getRole());
        }

        User updated = userRepository.save(target);
        if (request.getRole() != null && oldRole != request.getRole()) {
            emailService.sendRoleChangedEmail(updated.getEmail(), updated.getRole());
        }

        return toUserResponse(updated);
    }

    @Transactional
    public MessageResponse deactivateUser(UUID adminId, UUID targetUserId) {
        User admin = findUserById(adminId);
        assertCanManageUsers(admin);

        User target = findUserById(targetUserId);
        if (!isSameOrganization(admin, target)) {
            throw new ForbiddenActionException("Cannot deactivate user from another organization.");
        }

        target.setStatus(UserStatus.INACTIVE);
        userRepository.save(target);
        sessionService.revokeAllUserSessions(target.getId());
        emailService.sendAccountDeactivatedEmail(target.getEmail());

        return MessageResponse.builder().message("User deactivated successfully.").build();
    }

    @Transactional
    public MessageResponse reactivateUser(UUID adminId, UUID targetUserId) {
        User admin = findUserById(adminId);
        assertCanManageUsers(admin);

        User target = findUserById(targetUserId);
        if (!isSameOrganization(admin, target)) {
            throw new ForbiddenActionException("Cannot reactivate user from another organization.");
        }

        target.setStatus(UserStatus.ACTIVE);
        userRepository.save(target);
        emailService.sendAccountReactivatedEmail(target.getEmail());

        return MessageResponse.builder().message("User reactivated successfully.").build();
    }

    @Transactional
    public void deleteUser(UUID adminId, UUID targetUserId, DeleteUserRequest request) {
        User admin = findUserById(adminId);
        assertCanManageUsers(admin);

        User target = findUserById(targetUserId);
        if (!isSameOrganization(admin, target)) {
            throw new ForbiddenActionException("Cannot delete user from another organization.");
        }

        if (!target.getEmail().equalsIgnoreCase(request.getConfirmEmail())) {
            throw new ForbiddenActionException("Email confirmation does not match the target user.");
        }

        sessionService.revokeAllUserSessions(target.getId());
        // ⚠️ REVIEW LATER: deleteUser triggers anonymize_audit_logs — coordinate with audit log module
        userRepository.delete(target);
    }

    private User findUserById(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    private boolean isAdmin(User user) {
        return user.getRole() == UserRole.ADMIN || user.getRole() == UserRole.ORG_OWNER;
    }

    private void assertCanManageUsers(User requester) {
        if (!isAdmin(requester)) {
            throw new ForbiddenActionException("Only admins can perform this action.");
        }
    }

    private boolean isSameOrganization(User requester, User target) {
        return requester.getOrganizationId() != null
            && requester.getOrganizationId().equals(target.getOrganizationId());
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

        return UserResponse.builder()
            .id(user.getId())
            .email(user.getEmail())
            .firstName(user.getFirstName())
            .lastName(user.getLastName())
            .role(user.getRole())
            .organizationId(user.getOrganizationId())
            .organizationName(organizationName)
            .avatarUrl(user.getAvatarUrl())
//            .mfaEnabled(user.isMfaEnabled())
            .emailVerified(user.isEmailVerified())
            .createdAt(user.getCreatedAt())
            .lastLoginAt(user.getLastLoginAt())
            .preferences(preferences)
            .build();
    }

    private UserSummaryResponse toSummaryResponse(User user) {
        return UserSummaryResponse.builder()
            .id(user.getId())
            .email(user.getEmail())
            .firstName(user.getFirstName())
            .lastName(user.getLastName())
            .role(user.getRole())
            .status(user.getStatus())
            .lastLoginAt(user.getLastLoginAt())
            .createdAt(user.getCreatedAt())
            .build();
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
}
