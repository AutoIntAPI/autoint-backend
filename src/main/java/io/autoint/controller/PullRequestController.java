package io.autoint.controller;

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
import org.springframework.web.bind.annotation.RestController;

import io.autoint.enums.ProjectRole;
import io.autoint.model.dto.request.AddPRCommentRequest;
import io.autoint.model.dto.request.AnalyzePRRequest;
import io.autoint.model.dto.request.ApprovePRRequest;
import io.autoint.model.dto.request.BlockPRRequest;
import io.autoint.model.dto.request.PRListParams;
import io.autoint.model.dto.response.AnalysisStatusResponse;
import io.autoint.model.dto.response.AnalyzeQueuedResponse;
import io.autoint.model.dto.response.FixQueuedResponse;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.PRApprovalResponse;
import io.autoint.model.dto.response.PRCommentResponse;
import io.autoint.model.dto.response.PullRequestDetailResponse;
import io.autoint.model.dto.response.PullRequestSummaryResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.PullRequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequiredArgsConstructor
public class PullRequestController {

    private final PullRequestService pullRequestService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;

    @GetMapping("/api/pull-requests")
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
        // refactor to service layer to handle filtering, sorting, and pagination
        return ResponseEntity.ok(pullRequestService.listProjectPullRequests(projectId, userId, params));
    }

    @GetMapping("/api/pull-requests/{prId}")
    public ResponseEntity<PullRequestDetailResponse> getPullRequestById(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getPullRequest(prId, userId));
    }

    @PostMapping("/api/pull-requests/{prId}/analyze")
    public ResponseEntity<AnalyzeQueuedResponse> analyzePullRequest(
            @PathVariable UUID prId,
            @RequestBody(required = false) AnalyzePRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(pullRequestService.analyzePullRequest(prId, userId, request));
    }

    @PostMapping("/api/pull-requests/{prId}/fix")
    public ResponseEntity<FixQueuedResponse> fixPullRequest(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(pullRequestService.fixPullRequest(prId, userId));
    }

    @GetMapping("/api/pull-requests/{prId}/analysis/status")
    public ResponseEntity<AnalysisStatusResponse> getAnalysisStatus(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.getAnalysisStatus(prId, userId));
    }

    @PostMapping("/api/pull-requests/{prId}/approve")
    public ResponseEntity<PRApprovalResponse> approvePullRequest(
            @PathVariable UUID prId,
            @Valid @RequestBody ApprovePRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.approvePullRequest(prId, userId, request));
    }

    @PostMapping("/pull-requests/{prId}/block")
    public ResponseEntity<MessageResponse> blockPullRequest(
            @PathVariable UUID prId,
            @Valid @RequestBody BlockPRRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        pullRequestService.blockPullRequest(prId, userId, request);
        return ResponseEntity.ok(MessageResponse.builder().message("Pull request blocked successfully.").build());
    }

    @PostMapping("/pull-requests/{prId}/comments")
    public ResponseEntity<PRCommentResponse> addPRComment(
            @PathVariable UUID prId,
            @Valid @RequestBody AddPRCommentRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRWriteAccess(prId, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pullRequestService.addComment(prId, userId, request));
    }

    @GetMapping("/pull-requests/{prId}/comments")
    public ResponseEntity<List<PRCommentResponse>> listPRComments(@PathVariable UUID prId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requirePRAccess(prId, userId);
        return ResponseEntity.ok(pullRequestService.listComments(prId, userId));
    }
}
