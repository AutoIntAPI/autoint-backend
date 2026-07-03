package io.autoint.controller.project;

import io.autoint.dto.project.DependencyAnalysisRunResponse;
import io.autoint.dto.project.DependencyGraphResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.DependencyAnalysisDispatchService;
import io.autoint.service.project.ProjectDependencyAnalysisRunService.DependencyAnalysisRunCreation;
import io.autoint.service.project.ProjectDependencyGraphService;
import io.autoint.service.project.ProjectDependencyAnalysisRunService;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/projects/{projectId}/dependency-analyses")
public class ProjectDependencyAnalysisController {
    private final ProjectDependencyAnalysisRunService runService;
    private final ProjectDependencyGraphService graphService;
    private final DependencyAnalysisDispatchService dispatchService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping
    public ResponseEntity<List<DependencyAnalysisRunResponse>> listRuns(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(runService.listRuns(projectId, userId));
    }

    @GetMapping("/current")
    public ResponseEntity<DependencyAnalysisRunResponse> getCurrent(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(runService.getCurrentRun(projectId, userId));
    }

    @GetMapping("/{analysisRunId}/graph")
    public CompletableFuture<ResponseEntity<DependencyGraphResponse>> getGraph(
            @PathVariable UUID projectId,
            @PathVariable UUID analysisRunId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return graphService.getGraphAsync(projectId, analysisRunId, userId).thenApply(ResponseEntity::ok);
    }

    @PostMapping
    public ResponseEntity<DependencyAnalysisRunResponse> start(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        DependencyAnalysisRunCreation creation = runService.createQueuedRunForDispatch(projectId, userId);
        DependencyAnalysisRunResponse response = runService.toResponse(creation.run());
        if (creation.created() && response.getRepoCount() != null && response.getRepoCount() > 0) {
            dispatchService.dispatchAsync(response.getAnalysisRunId());
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }
}
