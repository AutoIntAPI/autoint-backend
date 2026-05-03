// add authorization as pre-authorize for all controller or each endpoint

package io.autoint.controller;

import io.autoint.model.dto.request.CreateUserRequest;
import io.autoint.model.dto.request.DeleteUserRequest;
import io.autoint.model.dto.request.ListUsersParams;
import io.autoint.model.dto.request.SelfDeactivateRequest;
import io.autoint.model.dto.request.UpdateCurrentUserRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;
import io.autoint.model.dto.request.UpdateUserRequest;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.UserPreferencesResponse;
import io.autoint.model.dto.response.UserResponse;
import io.autoint.model.dto.response.UserSummaryResponse;
import io.autoint.security.auth.CustomUserDetails;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@Validated
public class UserController {

    private final UserService userService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public UserController(UserService userService, AuthenticatedUserContextService authenticatedUserContextService) {
        this.userService = userService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<UserResponse> getCurrentUser(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        UUID userId = userDetails.getId();
        return ResponseEntity.ok(userService.getCurrentUser(userId));
    }

    @PatchMapping("/me")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<UserResponse> updateCurrentUser(@Valid @RequestBody UpdateCurrentUserRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.updateCurrentUser(userId, request));
    }

    @PatchMapping("/me/preferences")
    public ResponseEntity<UserPreferencesResponse> updateUserPreferences(
            @Valid @RequestBody UpdateUserPreferencesRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.updateUserPreferences(userId, request));
    }

    @PostMapping("/me/deactivate")
    public ResponseEntity<MessageResponse> selfDeactivateUser(@Valid @RequestBody SelfDeactivateRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.selfDeactivate(userId, request));
    }

    @GetMapping
    public ResponseEntity<List<UserSummaryResponse>> listUsers(@Valid @ModelAttribute ListUsersParams params) {
        UUID orgId = authenticatedUserContextService.getCurrentOrganizationId();
        return ResponseEntity.ok(userService.listUsers(orgId, params));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID userId) {
        UUID requesterId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.getUserById(requesterId, userId));
    }

    @PostMapping
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(adminId, request));
    }

    @PatchMapping("/{userId}")
    public ResponseEntity<UserResponse> updateUser(@PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.updateUser(adminId, userId, request));
    }

    @PostMapping("/{userId}/deactivate")
    public ResponseEntity<MessageResponse> deactivateUser(@PathVariable UUID userId) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.deactivateUser(adminId, userId));
    }

    @PostMapping("/{userId}/reactivate")
    public ResponseEntity<MessageResponse> reactivateUser(@PathVariable UUID userId) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.reactivateUser(adminId, userId));
    }

    @PostMapping("/{userId}/delete")
    public ResponseEntity<Void> deleteUser(@PathVariable UUID userId,
            @Valid @RequestBody DeleteUserRequest request) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        userService.deleteUser(adminId, userId, request);
        return ResponseEntity.noContent().build();
    }
}
