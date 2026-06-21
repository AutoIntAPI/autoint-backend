package io.autoint.controller.user;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.shared.MessageResponse;
import io.autoint.dto.user.SelfDeactivateRequest;
import io.autoint.dto.user.UpdateCurrentUserRequest;
import io.autoint.dto.user.UpdateUserPreferencesRequest;
import io.autoint.dto.user.UserPreferencesResponse;
import io.autoint.dto.user.UserResponse;
import io.autoint.security.auth.CustomUserDetails;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.user.UserService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/api/v1/users")
@Validated
@AllArgsConstructor
public class UserController {

    private final UserService userService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        UUID userId = userDetails.getId();
        return ResponseEntity.ok(userService.getCurrentUser(userId));
    }

    @PatchMapping("/me")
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

    @GetMapping("/me/preferences")
    public ResponseEntity<UserPreferencesResponse> getUserPreferences() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.getUserPreferences(userId));
    }

    @PostMapping("/me/deactivation")
    public ResponseEntity<MessageResponse> selfDeactivateUser(@Valid @RequestBody SelfDeactivateRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.selfDeactivate(userId, request));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID userId) {
        UUID requesterId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.getUserById(requesterId, userId));
    }

}
