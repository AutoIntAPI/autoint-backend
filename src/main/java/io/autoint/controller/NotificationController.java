package io.autoint.controller;

import io.autoint.enums.IntegrationType;
import io.autoint.model.dto.request.ConfigureSlackRequest;
import io.autoint.model.dto.request.TestEmailRequest;
import io.autoint.model.dto.request.TestSlackRequest;
import io.autoint.model.dto.request.UpdateUserPreferencesRequest;
import io.autoint.model.dto.response.IntegrationStatusResponse;
import io.autoint.model.dto.response.TestIntegrationResponse;
import io.autoint.model.dto.response.UserPreferencesResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.NotificationService;
import io.autoint.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@Validated
public class NotificationController {

    private final NotificationService notificationService;
    private final UserService userService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public NotificationController(NotificationService notificationService,
                                  UserService userService,
                                  AuthenticatedUserContextService authenticatedUserContextService) {
        this.notificationService = notificationService;
        this.userService = userService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    // ── Notification settings ─────────────────────────────────────────────────

    @GetMapping("/settings")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<UserPreferencesResponse> getNotificationSettings() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(notificationService.getNotificationSettings(userId));
    }

    @PatchMapping("/settings")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<UserPreferencesResponse> updateNotificationSettings(
            @Valid @RequestBody UpdateUserPreferencesRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(userService.updateUserPreferences(userId, request));
    }

    // ── Integrations ──────────────────────────────────────────────────────────

    @GetMapping("/integrations")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<IntegrationStatusResponse>> listIntegrations() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(notificationService.listIntegrations(userId));
    }

    @PostMapping("/integrations/slack/configure")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<UserPreferencesResponse> configureSlack(
            @Valid @RequestBody ConfigureSlackRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(notificationService.configureSlack(userId, request));
    }

    @PostMapping("/integrations/slack/test")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<TestIntegrationResponse> testSlack(
            @Valid @RequestBody TestSlackRequest request) {
        return ResponseEntity.ok(notificationService.testSlack(request));
    }

    @PostMapping("/integrations/email/test")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<TestIntegrationResponse> testEmail(
            @Valid @RequestBody TestEmailRequest request) {
        return ResponseEntity.ok(notificationService.testEmail(request));
    }

    @DeleteMapping("/integrations/{integrationType}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<Void> removeIntegration(
            @PathVariable IntegrationType integrationType) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        notificationService.removeIntegration(userId, integrationType);
        return ResponseEntity.noContent().build();
    }
}
