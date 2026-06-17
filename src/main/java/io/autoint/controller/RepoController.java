package io.autoint.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.model.dto.request.AttachRepoListParams;
import io.autoint.model.dto.request.BatchAttachReposRequest;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.dto.response.AttachableRepoPageResponse;
import io.autoint.model.dto.response.BatchAttachReposResponse;
import io.autoint.model.dto.response.ConnectRepoResponse;
import io.autoint.model.dto.response.RepoDetailResponse;
import io.autoint.model.dto.response.RepoSummaryResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.ProjectRepoAttachmentService;
import io.autoint.service.RepoService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@Validated
@AllArgsConstructor
public class RepoController {

    private final RepoService repoService;
    private final ProjectRepoAttachmentService projectRepoAttachmentService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;

    @PostMapping("/api/projects/{projectId}/repos")
    public ResponseEntity<ConnectRepoResponse> connectRepo(
            @PathVariable UUID projectId,
            @Valid @RequestBody ConnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(repoService.connectRepo(projectId, userId, request));
    }

    @GetMapping("/api/projects/{projectId}/repos")
    public ResponseEntity<List<RepoSummaryResponse>> listRepos(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.listRepos(projectId, userId));
    }

    @GetMapping("/api/projects/{projectId}/repos/attachable")
    public ResponseEntity<AttachableRepoPageResponse> listAttachableRepos(
            @PathVariable UUID projectId,
            @Valid @ModelAttribute AttachRepoListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectRepoAttachmentService.listAttachable(projectId, userId, params));
    }

    @PostMapping("/api/projects/{projectId}/repos/attach")
    public ResponseEntity<BatchAttachReposResponse> attachRepos(
            @PathVariable UUID projectId,
            @Valid @RequestBody BatchAttachReposRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectRepoAttachmentService.attachRepos(projectId, userId, request));
    }

    @GetMapping("/api/projects/{projectId}/repos/{repoId}")
    public ResponseEntity<RepoDetailResponse> getRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.getRepo(repoId, projectId, userId));
    }

    @PatchMapping("/api/projects/{projectId}/repos/{repoId}")
    public ResponseEntity<RepoDetailResponse> updateRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId,
            @Valid @RequestBody UpdateRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.updateRepo(repoId, projectId, userId, request));
    }

    @DeleteMapping("/api/projects/{projectId}/repos/{repoId}")
    public ResponseEntity<Void> deleteRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId,
            @RequestParam(required = false, defaultValue = "false") boolean deleteAnalysisHistory) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        repoService.deleteRepo(repoId, projectId, userId, deleteAnalysisHistory);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/repos/test-credentials")
    public ResponseEntity<Boolean> checkRepoCredentials(
            @Valid @RequestBody ConnectRepoRequest request) {
        return ResponseEntity.ok(repoService.isValidRepoCredentials(request));
    }
}
