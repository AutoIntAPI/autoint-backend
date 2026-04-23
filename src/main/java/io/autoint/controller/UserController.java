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
import io.autoint.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@Validated
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(@RequestHeader("X-User-Id") UUID userId) {
        return ResponseEntity.ok(userService.getCurrentUser(userId));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserResponse> updateCurrentUser(@RequestHeader("X-User-Id") UUID userId,
                                                          @Valid @RequestBody UpdateCurrentUserRequest request) {
        return ResponseEntity.ok(userService.updateCurrentUser(userId, request));
    }

    @PatchMapping("/me/preferences")
    public ResponseEntity<UserPreferencesResponse> updateUserPreferences(@RequestHeader("X-User-Id") UUID userId,
                                                                         @Valid @RequestBody UpdateUserPreferencesRequest request) {
        return ResponseEntity.ok(userService.updateUserPreferences(userId, request));
    }

    @PostMapping("/me/deactivate")
    public ResponseEntity<MessageResponse> selfDeactivateUser(@RequestHeader("X-User-Id") UUID userId,
                                                              @Valid @RequestBody SelfDeactivateRequest request) {
        return ResponseEntity.ok(userService.selfDeactivate(userId, request));
    }

    @GetMapping
    public ResponseEntity<List<UserSummaryResponse>> listUsers(@RequestHeader("X-Org-Id") UUID orgId,
                                                               @Valid @ModelAttribute ListUsersParams params) {
        return ResponseEntity.ok(userService.listUsers(orgId, params));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<UserResponse> getUserById(@RequestHeader("X-User-Id") UUID requesterId,
                                                    @PathVariable UUID userId) {
        return ResponseEntity.ok(userService.getUserById(requesterId, userId));
    }

    @PostMapping
    public ResponseEntity<UserResponse> createUser(@RequestHeader("X-User-Id") UUID adminId,
                                                   @Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(adminId, request));
    }

    @PatchMapping("/{userId}")
    public ResponseEntity<UserResponse> updateUser(@RequestHeader("X-User-Id") UUID adminId,
                                                   @PathVariable UUID userId,
                                                   @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(userService.updateUser(adminId, userId, request));
    }

    @PostMapping("/{userId}/deactivate")
    public ResponseEntity<MessageResponse> deactivateUser(@RequestHeader("X-User-Id") UUID adminId,
                                                          @PathVariable UUID userId) {
        return ResponseEntity.ok(userService.deactivateUser(adminId, userId));
    }

    @PostMapping("/{userId}/reactivate")
    public ResponseEntity<MessageResponse> reactivateUser(@RequestHeader("X-User-Id") UUID adminId,
                                                          @PathVariable UUID userId) {
        return ResponseEntity.ok(userService.reactivateUser(adminId, userId));
    }

    @PostMapping("/{userId}/delete")
    public ResponseEntity<Void> deleteUser(@RequestHeader("X-User-Id") UUID adminId,
                                           @PathVariable UUID userId,
                                           @Valid @RequestBody DeleteUserRequest request) {
        userService.deleteUser(adminId, userId, request);
        return ResponseEntity.noContent().build();
    }
}
