package io.autoint.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.enums.ProjectRole;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.dto.response.ConnectRepoResponse;
import io.autoint.model.dto.response.RepoDetailResponse;
import io.autoint.model.dto.response.RepoSummaryResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.RepoService;
import jakarta.validation.Valid;

@RestController
@Validated
public class RepoController {

    private final RepoService repoService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;

    public RepoController(RepoService repoService,
                          AuthenticatedUserContextService authenticatedUserContextService,
                          AuthorizationService authorizationService) {
        this.repoService = repoService;
        this.authenticatedUserContextService = authenticatedUserContextService;
        this.authorizationService = authorizationService;
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/projects/{projectId}/repos")
    public ResponseEntity<ConnectRepoResponse> connectRepo(
            @PathVariable UUID projectId,
            @Valid @RequestBody ConnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRole(userId,projectId,  ProjectRole.ADMIN, ProjectRole.OWNER);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(repoService.connectRepo(projectId, userId, request));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/projects/{projectId}/repos")
    public ResponseEntity<List<RepoSummaryResponse>> listRepos(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRole(userId, projectId, ProjectRole.ADMIN, ProjectRole.OWNER, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
        return ResponseEntity.ok(repoService.listRepos(projectId, userId));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/projects/{projectId}/repos/{repoId}")
    public ResponseEntity<RepoDetailResponse> getRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRepoAccess(repoId, userId);
        return ResponseEntity.ok(repoService.getRepo(repoId, projectId, userId));
    }

    @PreAuthorize("isAuthenticated()")
    @PatchMapping("/projects/{projectId}/repos/{repoId}")
    public ResponseEntity<RepoDetailResponse> updateRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId,
            @Valid @RequestBody UpdateRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRepoWriteAccess(repoId, userId);
        return ResponseEntity.ok(repoService.updateRepo(repoId, projectId, userId, request));
    }

    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/projects/{projectId}/repos/{repoId}")
    public ResponseEntity<Void> deleteRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId,
            @RequestParam(required = false, defaultValue = "false") boolean deleteAnalysisHistory) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRepoWriteAccess(repoId, userId);
        repoService.deleteRepo(repoId, projectId, userId, deleteAnalysisHistory);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/repos/test-credentials")
    public ResponseEntity<Boolean> checkRepoCredentials(
            @Valid @RequestBody ConnectRepoRequest request) {
        return ResponseEntity.ok(repoService.isValidRepoCredentials(request));
    }
}
