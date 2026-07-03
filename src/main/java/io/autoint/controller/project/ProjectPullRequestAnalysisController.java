package io.autoint.controller.project;

import io.autoint.dto.pullrequest.AnalysisReportResponse;
import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.pullrequest.PullRequestService;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/projects/{projectId}")
public class ProjectPullRequestAnalysisController {
    private final PullRequestService pullRequestService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping("/pull-request-analyses")
    public ResponseEntity<List<AnalysisRunResponse>> listRuns(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(pullRequestService.listProjectAnalysisRuns(projectId, userId));
    }

    @GetMapping("/analyses/{runId}/report")
    public CompletableFuture<ResponseEntity<AnalysisReportResponse>> getReport(
            @PathVariable UUID projectId,
            @PathVariable UUID runId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return pullRequestService.getAnalysisReportAsync(projectId, runId)
                .thenApply(ResponseEntity::ok);
    }
}
