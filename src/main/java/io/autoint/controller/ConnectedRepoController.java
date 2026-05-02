package io.autoint.controller;

import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.DisconnectRepoRequest;
import io.autoint.model.dto.request.ReconnectRepoRequest;
import io.autoint.model.dto.request.UpdateConnectedRepoRequest;
import io.autoint.model.dto.response.ConnectRepoResponse;
import io.autoint.model.dto.response.ConnectedRepoDetailResponse;
import io.autoint.model.dto.response.ConnectedRepoSummaryResponse;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.RepoConnectionTestResponse;
import io.autoint.model.dto.response.WebhookRefreshResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.ConnectedRepoService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/repositories")
@Validated
public class ConnectedRepoController {

    private final ConnectedRepoService connectedRepoService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public ConnectedRepoController(ConnectedRepoService connectedRepoService,
                                   AuthenticatedUserContextService authenticatedUserContextService) {
        this.connectedRepoService = connectedRepoService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @PreAuthorize("hasRole('USER')")
    @PostMapping
    public ResponseEntity<ConnectRepoResponse> connectRepo(@Valid @RequestBody ConnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(connectedRepoService.connectRepo(userId, request));
    }

    @PreAuthorize("hasRole('USER')")
    @GetMapping
    public ResponseEntity<List<ConnectedRepoSummaryResponse>> listRepositories() {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.listRepos(userId));
    }

    @PreAuthorize("hasRole('USER')")
    @GetMapping("/{repositoryId}")
    public ResponseEntity<ConnectedRepoDetailResponse> getRepositoryById(@PathVariable UUID repositoryId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.getRepo(repositoryId, userId));
    }

    @PreAuthorize("hasRole('USER')")
    @PatchMapping("/{repositoryId}")
    public ResponseEntity<ConnectedRepoDetailResponse> updateRepository(
            @PathVariable UUID repositoryId,
            @Valid @RequestBody UpdateConnectedRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.updateRepo(repositoryId, userId, request));
    }

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/{repositoryId}/disconnect")
    public ResponseEntity<MessageResponse> disconnectRepository(
            @PathVariable UUID repositoryId,
            @RequestBody(required = false) DisconnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.disconnectRepo(repositoryId, userId, request));
    }

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/{repositoryId}/reconnect")
    public ResponseEntity<ConnectedRepoDetailResponse> reconnectRepository(
            @PathVariable UUID repositoryId,
            @RequestBody(required = false) ReconnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.reconnectRepo(repositoryId, userId, request));
    }

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/{repositoryId}/webhook/refresh")
    public ResponseEntity<WebhookRefreshResponse> refreshWebhook(@PathVariable UUID repositoryId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.refreshWebhook(repositoryId, userId));
    }

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/{repositoryId}/test")
    public ResponseEntity<RepoConnectionTestResponse> testConnection(@PathVariable UUID repositoryId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(connectedRepoService.testConnection(repositoryId, userId));
    }
}
