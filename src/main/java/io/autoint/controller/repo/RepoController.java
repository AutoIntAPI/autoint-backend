package io.autoint.controller.repo;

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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.repo.AvailableRepoListParams;
import io.autoint.dto.repo.AvailableRepoPageResponse;
import io.autoint.dto.repo.BatchAttachReposRequest;
import io.autoint.dto.repo.BatchAttachReposResponse;
import io.autoint.dto.repo.ConnectRepoRequest;
import io.autoint.dto.repo.ConnectRepoResponse;
import io.autoint.dto.repo.RepoDetailResponse;
import io.autoint.dto.repo.RepoSummaryResponse;
import io.autoint.dto.repo.UpdateRepoRequest;
import io.autoint.dto.repo.ValidateRepoResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.ProjectRepoAttachmentService;
import io.autoint.service.repo.PATRepoService;
import io.autoint.service.repo.RepoService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@Validated
@AllArgsConstructor
@RequestMapping("/api/repos")
public class RepoController {

    private final RepoService repoService;
    private final PATRepoService patRepoService;
    private final ProjectRepoAttachmentService projectRepoAttachmentService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @PostMapping({ "", "/install" })
    public ResponseEntity<ConnectRepoResponse> installRepo(
            @Valid @RequestBody ConnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patRepoService.installRepo(request.getProjectId(), userId, request));
    }

    @GetMapping
    public ResponseEntity<List<RepoSummaryResponse>> listRepos(
            @RequestParam UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.listRepos(projectId, userId));
    }

    @GetMapping("/available")
    public ResponseEntity<AvailableRepoPageResponse> listAvailableRepos(
            @Valid @ModelAttribute AvailableRepoListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectRepoAttachmentService.listAvailableRepos(params.getProjectId(), userId, params));
    }

    @PostMapping("/attach")
    public ResponseEntity<BatchAttachReposResponse> attachRepos(
            @RequestParam UUID projectId,
            @Valid @RequestBody BatchAttachReposRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectRepoAttachmentService.attachRepos(projectId, userId, request));
    }

    @GetMapping("/{repoId}")
    public ResponseEntity<RepoDetailResponse> getRepo(
            @RequestParam UUID projectId,
            @PathVariable UUID repoId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.getRepo(repoId, projectId, userId));
    }

    @PatchMapping("/{repoId}")
    public ResponseEntity<RepoDetailResponse> updateRepo(
            @RequestParam UUID projectId,
            @PathVariable UUID repoId,
            @Valid @RequestBody UpdateRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.updateRepo(repoId, projectId, userId, request));
    }

    @DeleteMapping("/{repoId}")
    public ResponseEntity<Void> deleteRepo(
            @RequestParam UUID projectId,
            @PathVariable UUID repoId,
            @RequestParam(required = false, defaultValue = "false") boolean deleteAnalysisHistory) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        repoService.deleteRepo(repoId, projectId, userId, deleteAnalysisHistory);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/validate")
    public ResponseEntity<ValidateRepoResponse> validateRepo(
            @Valid @RequestBody ConnectRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(patRepoService.validateRepoConnection(request.getProjectId(), userId, request));
    }
}
