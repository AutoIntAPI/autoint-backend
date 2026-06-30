package io.autoint.controller.pullrequest;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.pullrequest.AddPRCommentRequest;
import io.autoint.dto.pullrequest.AnalysisStatusResponse;
import io.autoint.dto.pullrequest.AnalyzePRRequest;
import io.autoint.dto.pullrequest.AnalyzeQueuedResponse;
import io.autoint.dto.pullrequest.ApprovePRRequest;
import io.autoint.dto.pullrequest.BlockPRRequest;
import io.autoint.dto.pullrequest.PRApprovalResponse;
import io.autoint.dto.pullrequest.PRCommentResponse;
import io.autoint.dto.pullrequest.PRListParams;
import io.autoint.dto.pullrequest.PullRequestDetailResponse;
import io.autoint.dto.pullrequest.PullRequestSummaryResponse;
import io.autoint.dto.shared.MessageResponse;
import io.autoint.enums.ProjectRole;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.pullrequest.PullRequestService;
import io.autoint.service.pullrequest.workflow.PullRequestFixWorkflowService;
import io.autoint.dto.pullrequest.StartFixRequest;
import io.autoint.dto.pullrequest.ResumeFixRequest;
import io.autoint.dto.pullrequest.FixRunResponse;
import io.autoint.dto.pullrequest.FixTargetResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/projects/{projectId}/pull-requests")
public class PullRequestController {

    private final PullRequestService pullRequestService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;
    private final PullRequestFixWorkflowService fixWorkflowService;

    @GetMapping
    public ResponseEntity<List<PullRequestSummaryResponse>> listProjectPullRequests(
            @PathVariable UUID projectId,
            @RequestParam(required = false) UUID repositoryId,
            @RequestParam(required = false) io.autoint.enums.PRStatus status,
            @RequestParam(required = false) io.autoint.enums.AnalysisStatus analysisStatus,
            @RequestParam(required = false) Boolean hasBreakingChanges,
            @RequestParam(required = false) io.autoint.enums.Severity severity,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) java.time.Instant dateFrom,
            @RequestParam(required = false) java.time.Instant dateTo,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortOrder) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        PRListParams params = new PRListParams();
        params.setProjectId(projectId);
        params.setRepositoryId(repositoryId);
        params.setStatus(status);
        params.setAnalysisStatus(analysisStatus);
        params.setHasBreakingChanges(hasBreakingChanges);
        params.setSeverity(severity);
        params.setAuthor(author);
        params.setDateFrom(dateFrom);
        params.setDateTo(dateTo);
        params.setSortBy(sortBy);
        params.setSortOrder(sortOrder);

        authorizationService.requireRole(userId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);

        if (params.getRepositoryId() != null) {
            authorizationService.requireRepoAttachedToProject(projectId, params.getRepositoryId());
        }

        return ResponseEntity.ok(pullRequestService.listPullRequests(projectId, userId, params));
    }

    @GetMapping("/{prId}")
    public ResponseEntity<PullRequestDetailResponse> getPullRequestById(
            @PathVariable UUID projectId,
            @PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getPullRequest(projectId, prId, userId));
    }

    @PostMapping("/{prId}/analyze")
    public ResponseEntity<AnalyzeQueuedResponse> analyzePullRequest(
            @PathVariable UUID projectId,
            @PathVariable UUID prId,
            @RequestBody(required = false) AnalyzePRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(pullRequestService.analyzePullRequest(projectId, prId, userId, request));
    }

    @GetMapping("/{prId}/analysis/status")
    public ResponseEntity<AnalysisStatusResponse> getAnalysisStatus(
            @PathVariable UUID projectId,
            @PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getAnalysisStatus(prId, userId));
    }

    @PostMapping("/{prId}/approve")
    public ResponseEntity<PRApprovalResponse> approvePullRequest(
            @PathVariable UUID projectId,
            @PathVariable UUID prId,
            @Valid @RequestBody ApprovePRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.approvePullRequest(prId, userId, request));
    }

    @PostMapping("/{prId}/block")
    public ResponseEntity<MessageResponse> blockPullRequest(
            @PathVariable UUID projectId,
            @PathVariable UUID prId,
            @Valid @RequestBody BlockPRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        pullRequestService.blockPullRequest(prId, userId, request);
        return ResponseEntity.ok(MessageResponse.builder().message("Pull request blocked successfully.").build());
    }

    @PostMapping("/{prId}/comments")
    public ResponseEntity<PRCommentResponse> addPRComment(
            @PathVariable UUID projectId,
            @PathVariable UUID prId,
            @Valid @RequestBody AddPRCommentRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pullRequestService.addComment(prId, userId, request));
    }

    @GetMapping("/{prId}/comments")
    public ResponseEntity<List<PRCommentResponse>> listPRComments(
            @PathVariable UUID projectId,
            @PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.listComments(prId, userId));
    }

    @GetMapping("/{prId}/analyses")
    public ResponseEntity<List<io.autoint.dto.pullrequest.AnalysisRunResponse>> listAnalysisRuns(
            @PathVariable UUID projectId, @PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.listAnalysisRuns(projectId, prId));
    }

    @GetMapping("/{prId}/analyses/{runId}")
    public ResponseEntity<io.autoint.dto.pullrequest.AnalysisRunResponse> getAnalysisRun(
            @PathVariable UUID projectId, @PathVariable UUID prId, @PathVariable UUID runId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getAnalysisRun(projectId, prId, runId));
    }

    @GetMapping("/{prId}/fix-targets")
    public ResponseEntity<List<FixTargetResponse>> getFixTargets(
            @PathVariable UUID projectId, @PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(fixWorkflowService.targets(projectId, prId));
    }

    @PostMapping("/{prId}/fixes")
    public ResponseEntity<FixRunResponse> startFix(
            @PathVariable UUID projectId, @PathVariable UUID prId,
            @Valid @RequestBody StartFixRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        FixRunResponse response = fixWorkflowService.start(projectId, prId, userId, request);
        fixWorkflowService.dispatchStartAsync(projectId, prId, response.getId());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(response);
    }

    @GetMapping("/{prId}/fixes")
    public ResponseEntity<List<FixRunResponse>> listFixes(
            @PathVariable UUID projectId, @PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(fixWorkflowService.list(projectId, prId));
    }

    @GetMapping("/{prId}/fixes/{fixRunId}")
    public ResponseEntity<FixRunResponse> getFix(
            @PathVariable UUID projectId, @PathVariable UUID prId, @PathVariable UUID fixRunId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(fixWorkflowService.get(projectId, prId, fixRunId));
    }

    @PostMapping("/{prId}/fixes/{fixRunId}/resume")
    public ResponseEntity<FixRunResponse> resumeFix(
            @PathVariable UUID projectId, @PathVariable UUID prId, @PathVariable UUID fixRunId,
            @Valid @RequestBody ResumeFixRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        FixRunResponse response = fixWorkflowService.resume(projectId, prId, fixRunId, request);
        fixWorkflowService.dispatchResumeAsync(fixRunId, request.decision(), request.notes());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }
}
