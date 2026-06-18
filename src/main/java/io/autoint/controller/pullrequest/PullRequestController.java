package io.autoint.controller.pullrequest;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.enums.ProjectRole;
import io.autoint.dto.pullrequest.AddPRCommentRequest;
import io.autoint.dto.pullrequest.AnalyzePRRequest;
import io.autoint.dto.pullrequest.ApprovePRRequest;
import io.autoint.dto.pullrequest.BlockPRRequest;
import io.autoint.dto.pullrequest.PRListParams;
import io.autoint.dto.pullrequest.AnalysisStatusResponse;
import io.autoint.dto.pullrequest.AnalyzeQueuedResponse;
import io.autoint.dto.pullrequest.FixQueuedResponse;
import io.autoint.dto.shared.MessageResponse;
import io.autoint.dto.pullrequest.PRApprovalResponse;
import io.autoint.dto.pullrequest.PRCommentResponse;
import io.autoint.dto.pullrequest.PullRequestDetailResponse;
import io.autoint.dto.pullrequest.PullRequestSummaryResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.pullrequest.PullRequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/pull-requests")
public class PullRequestController {

    private final PullRequestService pullRequestService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;

    @GetMapping
    public ResponseEntity<List<PullRequestSummaryResponse>> listProjectPullRequests(
            @Valid @ModelAttribute PRListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        UUID projectId = params.getProjectId();

        // require user to have access to project 
        authorizationService.requireRole(userId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);

        // require repo exist in project if repositoryId is provided
        if (params.getRepositoryId() != null) {
            authorizationService.requireRepoAttachedToProject(projectId, params.getRepositoryId());
        }

        // build response using params and userId
        return ResponseEntity.ok(pullRequestService.listPullRequests(projectId, userId, params));
    }

    @GetMapping("/{prId}")
    public ResponseEntity<PullRequestDetailResponse> getPullRequestById(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getPullRequest(prId, userId));
    }

    @PostMapping("/{prId}/analyze")
    public ResponseEntity<AnalyzeQueuedResponse> analyzePullRequest(
            @PathVariable UUID prId,
            @RequestBody(required = false) AnalyzePRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(pullRequestService.analyzePullRequest(prId, userId, request));
    }

    @PostMapping("/{prId}/fix")
    public ResponseEntity<FixQueuedResponse> fixPullRequest(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(pullRequestService.fixPullRequest(prId, userId));
    }

    @GetMapping("/{prId}/analysis/status")
    public ResponseEntity<AnalysisStatusResponse> getAnalysisStatus(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getAnalysisStatus(prId, userId));
    }

    @PostMapping("/{prId}/approve")
    public ResponseEntity<PRApprovalResponse> approvePullRequest(
            @PathVariable UUID prId,
            @Valid @RequestBody ApprovePRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.approvePullRequest(prId, userId, request));
    }

    @PostMapping("/{prId}/block")
    public ResponseEntity<MessageResponse> blockPullRequest(
            @PathVariable UUID prId,
            @Valid @RequestBody BlockPRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        pullRequestService.blockPullRequest(prId, userId, request);
        return ResponseEntity.ok(MessageResponse.builder().message("Pull request blocked successfully.").build());
    }

    @PostMapping("/{prId}/comments")
    public ResponseEntity<PRCommentResponse> addPRComment(
            @PathVariable UUID prId,
            @Valid @RequestBody AddPRCommentRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pullRequestService.addComment(prId, userId, request));
    }

    @GetMapping("/{prId}/comments")
    public ResponseEntity<List<PRCommentResponse>> listPRComments(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.listComments(prId, userId));
    }
}
