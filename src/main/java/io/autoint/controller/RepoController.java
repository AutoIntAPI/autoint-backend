package io.autoint.controller;

import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.dto.response.RepoDetailResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.RepoService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
public class RepoController {

    private final RepoService repoService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public RepoController(RepoService repoService,
                          AuthenticatedUserContextService authenticatedUserContextService) {
        this.repoService = repoService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @GetMapping("/repos/{repoId}")
    public ResponseEntity<RepoDetailResponse> getRepository(@PathVariable UUID repoId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.getRepo(repoId, userId));
    }

    @PatchMapping("/repos/{repoId}")
    public ResponseEntity<RepoDetailResponse> updateRepository(@PathVariable UUID repoId,
                                                               @Valid @RequestBody UpdateRepoRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(repoService.updateRepo(repoId, userId, request));
    }

    @DeleteMapping("/repos/{repoId}")
    public ResponseEntity<Void> deleteRepository(@PathVariable UUID repoId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        repoService.deleteRepo(repoId, userId);
        return ResponseEntity.noContent().build();
    }
}