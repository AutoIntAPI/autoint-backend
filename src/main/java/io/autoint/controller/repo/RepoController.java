package io.autoint.controller.repo;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.repo.AvailableRepoListParams;
import io.autoint.dto.repo.AvailableRepoResponse;
import io.autoint.dto.repo.BatchAttachReposRequest;
import io.autoint.dto.repo.BatchAttachReposResponse;
import io.autoint.dto.repo.ConnectProjectRepoRequest;
import io.autoint.dto.repo.ConnectRepoRequest;
import io.autoint.dto.repo.ConnectRepoResponse;
import io.autoint.dto.repo.RepoDetailResponse;
import io.autoint.dto.repo.RepoSummaryResponse;
import io.autoint.dto.repo.UpdateRepoRequest;
import io.autoint.dto.repo.ValidateRepoResponse;
import io.autoint.dto.shared.MessageResponse;
import io.autoint.enums.RepoProvider;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.ProjectRepoAttachmentService;
import io.autoint.service.repo.PATRepoService;
import io.autoint.service.repo.RepoService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@Validated
@AllArgsConstructor
@RequestMapping("/api/v1/projects/{projectId}/repos")
public class RepoController {

    private final RepoService repoService;
    private final PATRepoService patRepoService;
    private final ProjectRepoAttachmentService projectRepoAttachmentService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @PostMapping
    public ResponseEntity<ConnectRepoResponse> installRepo(
            @PathVariable UUID projectId,
            @Valid @RequestBody ConnectProjectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patRepoService.installRepo(projectId, userId, toConnectRepoRequest(projectId, request)));
    }

    @GetMapping
    public ResponseEntity<List<RepoSummaryResponse>> listRepos(
            @PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.listRepos(projectId, userId));
    }

    @GetMapping("/available")
    public ResponseEntity<List<AvailableRepoResponse>> listAvailableRepos(
            @PathVariable UUID projectId,
            @RequestParam(required = false, defaultValue = "GITHUB") RepoProvider provider,
            @RequestParam(required = false) String query,
            @RequestParam(required = false, defaultValue = "0") Integer page,
            @RequestParam(required = false, defaultValue = "20") Integer size) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        AvailableRepoListParams params = new AvailableRepoListParams();
        params.setProjectId(projectId);
        params.setProvider(provider);
        params.setQuery(query);
        params.setPage(page);
        params.setSize(size);
        return ResponseEntity.ok(projectRepoAttachmentService.listAvailableRepos(projectId, userId, params).getItems());
    }

    @PostMapping("/attachments")
    public ResponseEntity<BatchAttachReposResponse> attachRepos(
            @PathVariable UUID projectId,
            @Valid @RequestBody BatchAttachReposRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectRepoAttachmentService.attachRepos(projectId, userId, request));
    }

    @GetMapping("/{repoId}")
    public ResponseEntity<RepoDetailResponse> getRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.getRepo(repoId, projectId, userId));
    }

    @PatchMapping("/{repoId}")
    public ResponseEntity<RepoDetailResponse> updateRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId,
            @Valid @RequestBody UpdateRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.updateRepo(repoId, projectId, userId, request));
    }

    @DeleteMapping("/{repoId}")
    public ResponseEntity<MessageResponse> deleteRepo(
            @PathVariable UUID projectId,
            @PathVariable UUID repoId,
            @RequestParam(required = false, defaultValue = "false") boolean deleteAnalysisHistory) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        repoService.deleteRepo(repoId, projectId, userId, deleteAnalysisHistory);
        return ResponseEntity.ok(MessageResponse.builder().message("Repository detached successfully.").build());
    }

    @PostMapping("/validation")
    public ResponseEntity<ValidateRepoResponse> validateRepo(
            @PathVariable UUID projectId,
            @Valid @RequestBody ConnectProjectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(patRepoService.validateRepoConnection(projectId, userId, toConnectRepoRequest(projectId, request)));
    }

    private ConnectRepoRequest toConnectRepoRequest(UUID projectId, ConnectProjectRepoRequest request) {
        return ConnectRepoRequest.builder()
                .projectId(projectId)
                .provider(request.provider())
                .repositoryUrl(request.repositoryUrl())
                .accessToken(request.accessToken())
                .validationToken(request.validationToken())
                .webhookSecret(request.webhookSecret())
                .autoAnalyze(request.autoAnalyze())
                .defaultBranch(request.defaultBranch())
                .build();
    }
}
