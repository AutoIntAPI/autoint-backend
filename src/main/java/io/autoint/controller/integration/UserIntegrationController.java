package io.autoint.controller.integration;

import io.autoint.dto.integration.EmailIntegrationRequest;
import io.autoint.dto.integration.IntegrationConfigResponse;
import io.autoint.dto.integration.SlackIntegrationRequest;
import io.autoint.dto.integration.TestIntegrationResponse;
import io.autoint.dto.shared.MessageResponse;
import io.autoint.enums.IntegrationScopeType;
import io.autoint.enums.IntegrationType;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.integration.configuration.ScopedIntegrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users/me/integrations")
public class UserIntegrationController {

    private final ScopedIntegrationService scopedIntegrationService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping("/{type}")
    public ResponseEntity<IntegrationConfigResponse> get(@PathVariable IntegrationType type) {
        return ResponseEntity.ok(scopedIntegrationService.getIntegration(
                IntegrationScopeType.USER,
                authenticatedUserContextService.getCurrentUserId(),
                authenticatedUserContextService.getCurrentUserId(),
                type));
    }

    @PutMapping("/slack")
    public ResponseEntity<IntegrationConfigResponse> putSlack(@Valid @RequestBody SlackIntegrationRequest request) {
        return ResponseEntity.ok(scopedIntegrationService.putSlack(
                IntegrationScopeType.USER,
                authenticatedUserContextService.getCurrentUserId(),
                authenticatedUserContextService.getCurrentUserId(),
                request));
    }

    @PutMapping("/email")
    public ResponseEntity<IntegrationConfigResponse> putEmail(@Valid @RequestBody EmailIntegrationRequest request) {
        return ResponseEntity.ok(scopedIntegrationService.putEmail(
                IntegrationScopeType.USER,
                authenticatedUserContextService.getCurrentUserId(),
                authenticatedUserContextService.getCurrentUserId(),
                request));
    }

    @DeleteMapping("/{type}")
    public ResponseEntity<MessageResponse> delete(@PathVariable IntegrationType type) {
        scopedIntegrationService.deleteIntegration(
                IntegrationScopeType.USER,
                authenticatedUserContextService.getCurrentUserId(),
                authenticatedUserContextService.getCurrentUserId(),
                type);
        return ResponseEntity.ok(MessageResponse.builder().message("Integration removed successfully.").build());
    }

    @PostMapping("/{type}/test")
    public ResponseEntity<TestIntegrationResponse> test(@PathVariable IntegrationType type) {
        return ResponseEntity.ok(scopedIntegrationService.testIntegration(
                IntegrationScopeType.USER,
                authenticatedUserContextService.getCurrentUserId(),
                authenticatedUserContextService.getCurrentUserId(),
                type));
    }
}
