package io.autoint.service.pullrequest;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.constant.PRConstants;
import io.autoint.dto.pullrequest.AddPRCommentRequest;
import io.autoint.dto.pullrequest.AnalysisStatusResponse;
import io.autoint.dto.pullrequest.AnalyzePRRequest;
import io.autoint.dto.pullrequest.AnalyzeQueuedResponse;
import io.autoint.dto.pullrequest.ApprovePRRequest;
import io.autoint.dto.pullrequest.BlockPRRequest;
import io.autoint.dto.pullrequest.BreakingChangeResponse;
import io.autoint.dto.pullrequest.DependencyImpactResponse;
import io.autoint.dto.pullrequest.LLMAnalysisResponse;
import io.autoint.dto.pullrequest.PRApprovalResponse;
import io.autoint.dto.pullrequest.PRCommentResponse;
import io.autoint.dto.pullrequest.PRListParams;
import io.autoint.dto.pullrequest.PullRequestDetailResponse;
import io.autoint.dto.pullrequest.PullRequestSummaryResponse;
import io.autoint.entity.PRComment;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.User;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.Severity;
import io.autoint.event.PRApprovedEvent;
import io.autoint.event.PRBlockedEvent;
import io.autoint.event.PRCommentAddedEvent;
import io.autoint.exception.ConflictException;
import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnprocessableException;
import io.autoint.repository.pullrequest.PRCommentRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.user.UserRepository;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.pullrequest.workflow.PullRequestAnalysisWorkflowService;
import io.autoint.service.pullrequest.workflow.AnalysisRunPersistenceService;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.service.integration.client.GitHubApiClient;
import io.autoint.service.pullrequest.workflow.GitHubRepoTokenResolver;
import io.autoint.dto.pullrequest.GitHubCommentResponse;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PullRequestService {

    private final PullRequestRepository pullRequestRepository;
    private final PRCommentRepository prCommentRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PullRequestAnalysisWorkflowService analysisWorkflowService;
    private final PullRequestAnalysisRunRepository analysisRunRepository;
    private final AnalysisRunPersistenceService analysisRunPersistenceService;
    private final ProjectRepoAttachmentRepository attachmentRepository;
    private final GatewayDiffAnalysisClient gatewayDiffClient;
    private final GitHubApiClient gitHubApiClient;
    private final GitHubRepoTokenResolver tokenResolver;

    @Transactional(readOnly = true)
    public List<PullRequestSummaryResponse> listPullRequests(
            UUID projectId,
            UUID callerId,
            PRListParams params) {
        List<PullRequest> prs;

        if (params.getRepositoryId() != null) {
            prs = pullRequestRepository.findByProjectIdAndRepositoryId(
                    projectId,
                    params.getRepositoryId());
        } else {
            prs = pullRequestRepository.findByProjectId(projectId);
        }

        return filterAndMapPullRequests(projectId, prs, params);
    }

    private List<PullRequestSummaryResponse> filterAndMapPullRequests(UUID projectId, List<PullRequest> prs, PRListParams params) {
        return prs.stream()
                .filter(pr -> params == null || params.getStatus() == null || pr.getStatus() == params.getStatus())
                .filter(pr -> params == null || params.getAnalysisStatus() == null
                        || pr.getAnalysisStatus() == params.getAnalysisStatus())
                .filter(pr -> {
                    if (params == null || params.getHasBreakingChanges() == null)
                        return true;
                    boolean hasBreaking = !currentBreakingChanges(projectId, pr.getId()).isEmpty();
                    return hasBreaking == params.getHasBreakingChanges();
                })
                .filter(pr -> {
                    if (params == null || params.getSeverity() == null)
                        return true;
                    return currentBreakingChanges(projectId, pr.getId()).stream()
                            .anyMatch(change -> toSeverity(change.changeDegree()) == params.getSeverity());
                })
                .filter(pr -> params == null || params.getAuthor() == null || params.getAuthor().isBlank()
                        || pr.getAuthor().equalsIgnoreCase(params.getAuthor().trim()))
                .filter(pr -> params == null || params.getDateFrom() == null
                        || !pr.getCreatedAt().isBefore(params.getDateFrom()))
                .filter(pr -> params == null || params.getDateTo() == null
                        || !pr.getCreatedAt().isAfter(params.getDateTo()))
                .sorted(buildComparator(params))
                .map(pr -> toSummaryResponse(projectId, pr))
                .toList();
    }

    @Transactional(readOnly = true)
    public PullRequestDetailResponse getPullRequest(UUID projectId, UUID prId, UUID callerId) {
        requireProjectPullRequest(projectId, prId);
        PullRequest pr = findPullRequest(prId);
        String accessToken = tokenResolver.resolveAccessToken(pr.getRepo());
        
        GitHubApiClient.PullRequestInfo githubInfo = null;
        List<GitHubApiClient.GitHubComment> githubComments = List.of();
        
        try {
            githubInfo = gitHubApiClient.fetchPullRequestMetadata(pr.getRepo().getFullName(), pr.getPrNumber(), accessToken);
            githubComments = gitHubApiClient.fetchPullRequestComments(pr.getRepo().getFullName(), pr.getPrNumber(), accessToken);
        } catch (Exception ex) {
        }

        return toDetailResponse(projectId, pr, githubInfo, githubComments);
    }

    @Transactional
    public AnalyzeQueuedResponse analyzePullRequest(UUID projectId, UUID prId, UUID callerId, AnalyzePRRequest req) {
        PullRequest pr = findPullRequest(prId);
        AnalysisRunResponse run = analysisWorkflowService.queueAndDispatchAsync(
                projectId, pr, callerId, AnalysisTrigger.MANUAL);
        Instant estimatedCompletion = Instant.now().plus(PRConstants.ANALYSIS_ESTIMATED_MINUTES, ChronoUnit.MINUTES);
        return AnalyzeQueuedResponse.builder()
                .message("Pull request queued for analysis.")
                .analysisJobId(run.getId())
                .estimatedCompletionTime(estimatedCompletion)
                .build();
    }

    @Transactional(readOnly = true)
    public List<AnalysisRunResponse> listAnalysisRuns(UUID projectId, UUID prId) {
        requireProjectPullRequest(projectId, prId);
        return analysisRunRepository.findByProjectIdAndPullRequestIdOrderByCreatedAtDesc(projectId, prId).stream()
                .map(analysisRunPersistenceService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AnalysisRunResponse getAnalysisRun(UUID projectId, UUID prId, UUID runId) {
        requireProjectPullRequest(projectId, prId);
        return analysisRunRepository.findByIdAndProjectIdAndPullRequestId(runId, projectId, prId)
                .map(analysisRunPersistenceService::toResponse)
                .orElseThrow(() -> new NotFoundException("Analysis run not found: " + runId));
    }

    @Transactional(readOnly = true)
    public List<AnalysisRunResponse> listProjectAnalysisRuns(UUID projectId, UUID callerId) {
        return analysisRunRepository.findTop100ByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(analysisRunPersistenceService::toResponse)
                .toList();
    }

    @org.springframework.scheduling.annotation.Async
    @Transactional(readOnly = true)
    public java.util.concurrent.CompletableFuture<io.autoint.dto.pullrequest.AnalysisReportResponse> getAnalysisReportAsync(UUID projectId, UUID runId) {
        PullRequestAnalysisRun run = analysisRunRepository.findDetailedById(runId)
                .filter(r -> r.getProject().getId().equals(projectId))
                .orElseThrow(() -> new NotFoundException("Analysis run not found: " + runId));

        List<GatewayDiffAnalysisClient.ApiChangeRecord> apiChanges = List.of();
        GatewayDiffAnalysisClient.AnalysisTaskResponse engineTask = null;
        try {
            engineTask = gatewayDiffClient.getTask(run.getId().toString());
        } catch (Exception ex) {
            // Log and swallow exception to still return backend metadata if gateway fails.
        }
        if (run.getStatus() == AnalysisStatus.COMPLETED) {
            try {
                apiChanges = gatewayDiffClient.getApiChangesByAnalysis(run.getId());
            } catch (Exception ex) {
                // Log and swallow exception to still return metadata if gateway fails
            }
        }

        boolean isBreaking = apiChanges.stream().anyMatch(change -> "major".equalsIgnoreCase(change.changeDegree()));
        PullRequest pr = run.getPullRequest();

        io.autoint.dto.pullrequest.AnalysisReportResponse response = io.autoint.dto.pullrequest.AnalysisReportResponse.builder()
                .id(run.getId())
                .status(run.getStatus().name())
                .engineStatus(engineTask == null ? null : engineTask.status())
                .rawReport(engineTask == null ? null : engineTask.report())
                .engineError(engineTask == null ? null : engineTask.error())
                .isBreaking(isBreaking)
                .summary(run.getSummary())
                .confidence(run.getConfidence())
                .suggestedActions(run.getSuggestedActions() != null ? new java.util.ArrayList<>(run.getSuggestedActions()) : java.util.List.of())
                .prId(pr.getId())
                .prNumber(String.valueOf(pr.getPrNumber()))
                .prTitle(pr.getTitle())
                .repositoryName(pr.getRepo().getName())
                .repositoryFullName(pr.getRepo().getFullName())
                .breakingChanges(apiChanges)
                .startedAt(run.getStartedAt())
                .completedAt(run.getCompletedAt())
                .createdAt(run.getCreatedAt())
                .build();

        return java.util.concurrent.CompletableFuture.completedFuture(response);
    }

    @Transactional(readOnly = true)
    public AnalysisStatusResponse getAnalysisStatus(UUID prId, UUID callerId) {
        PullRequest pr = findPullRequest(prId);

        // ⚠️ REVIEW LATER: real-time progress tracking not yet implemented — progress
        // is a static mapping by status
        int progress = switch (pr.getAnalysisStatus()) {
            case PENDING -> 0;
            case IN_PROGRESS -> 50;
            case COMPLETED -> 100;
            case FAILED -> 0;
        };

        return AnalysisStatusResponse.builder()
                .status(pr.getAnalysisStatus().name())
                .progress(progress)
                .currentStep(null)
                .startedAt(pr.getAnalysisStartedAt())
                .estimatedCompletion(null)
                .build();
    }

    @Transactional
    public PRApprovalResponse approvePullRequest(UUID prId, UUID callerId, ApprovePRRequest req) {
        User caller = findUser(callerId);
        PullRequest pr = findPullRequest(prId);

        if (pr.getApprovedBy() != null) {
            throw new ConflictException("This pull request has already been approved.");
        }

        boolean hasBreakingChanges = !currentBreakingChanges(prId).isEmpty();
        if (hasBreakingChanges && !Boolean.TRUE.equals(req.getAcknowledgeBreakingChanges())) {
            throw new UnprocessableException(
                    "This PR has breaking changes. Set acknowledgeBreakingChanges=true to confirm approval.");
        }

        Instant now = Instant.now();
        pr.setApprovedBy(callerId);
        pr.setApprovedAt(now);
        pr.setApprovalComment(req.getComment());
        pullRequestRepository.save(pr);

        // ⚠️ REVIEW LATER: post_github_comment, update_pr_status,
        // send_approval_notification not yet implemented
        eventPublisher.publishEvent(new PRApprovedEvent(prId, pr.getRepo().getId(), callerId));

        String approverName = caller.getDisplayName() != null && !caller.getDisplayName().isBlank()
                ? caller.getDisplayName().trim()
                : caller.getEmail();

        return PRApprovalResponse.builder()
                .message("Pull request approved successfully.")
                .approvedBy(approverName.trim())
                .approvedAt(now)
                .build();
    }

    @Transactional
    public void blockPullRequest(UUID prId, UUID callerId, BlockPRRequest req) {
        PullRequest pr = findPullRequest(prId);

        Instant now = Instant.now();
        pr.setBlockedBy(callerId);
        pr.setBlockedAt(now);
        pr.setBlockReason(req.getReason());
        pullRequestRepository.save(pr);

        // ⚠️ REVIEW LATER: post_github_comment and update_pr_status not yet implemented
        eventPublisher.publishEvent(new PRBlockedEvent(prId, pr.getRepo().getId(), callerId, req.getReason()));
    }

    @Transactional
    public PRCommentResponse addComment(UUID prId, UUID callerId, AddPRCommentRequest req) {
        PullRequest pr = findPullRequest(prId);

        PRComment comment = PRComment.builder()
                .pullRequest(pr)
                .authorId(callerId)
                .content(req.getContent())
                .mentions(req.getMentions() != null ? req.getMentions() : List.of())
                .build();

        PRComment saved = prCommentRepository.save(comment);

        // ⚠️ REVIEW LATER: notify_mentioned_users not yet implemented
        eventPublisher.publishEvent(new PRCommentAddedEvent(saved.getId(), prId, callerId, saved.getMentions()));

        return toCommentResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<PRCommentResponse> listComments(UUID prId, UUID callerId) {
        PullRequest pr = findPullRequest(prId);

        return prCommentRepository.findByPullRequestIdOrderByCreatedAtAsc(prId)
                .stream()
                .map(this::toCommentResponse)
                .toList();
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private PullRequest findPullRequest(UUID prId) {
        return pullRequestRepository.findById(prId)
                .orElseThrow(() -> new NotFoundException("Pull request not found: " + prId));
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
    }

    private PullRequest requireProjectPullRequest(UUID projectId, UUID prId) {
        PullRequest pr = findPullRequest(prId);
        if (!attachmentRepository.existsByProject_IdAndRepo_Id(projectId, pr.getRepo().getId())) {
            throw new NotFoundException("Pull request does not belong to project: " + projectId);
        }
        return pr;
    }

    private Comparator<PullRequest> buildComparator(PRListParams params) {
        String sortBy = (params == null || params.getSortBy() == null || params.getSortBy().isBlank())
                ? "createdAt"
                : params.getSortBy().trim();
        boolean desc = params == null || params.getSortOrder() == null
                || !params.getSortOrder().equalsIgnoreCase("asc");

        Comparator<PullRequest> comparator = switch (sortBy) {
            case "updatedAt" ->
                Comparator.comparing(PullRequest::getUpdatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "prNumber" ->
                Comparator.comparing(PullRequest::getPrNumber, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparing(PullRequest::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };

        return desc ? comparator.reversed() : comparator;
    }

    private PullRequestSummaryResponse toSummaryResponse(UUID projectId, PullRequest pr) {
        List<GatewayDiffAnalysisClient.ApiChangeRecord> bcs = currentBreakingChanges(projectId, pr.getId());
        String highestSeverity = bcs.stream()
                .map(change -> toSeverity(change.changeDegree()))
                .max(Comparator.comparingInt(Severity::ordinal))
                .map(Severity::name)
                .orElse(null);

        return PullRequestSummaryResponse.builder()
                .id(pr.getId())
                .repositoryId(pr.getRepo().getId())
                .repositoryName(pr.getRepo().getName())
                .repositoryFullName(pr.getRepo().getFullName())
                .prNumber(pr.getPrNumber())
                .title(pr.getTitle())
                .author(pr.getAuthor())
                .status(pr.getStatus().name())
                .analysisStatus(pr.getAnalysisStatus().name())
                .breakingChangesCount(bcs.size())
                .highestSeverity(highestSeverity)
                .createdAt(pr.getCreatedAt())
                .analyzedAt(pr.getAnalysisCompletedAt())
                .build();
    }

    private PullRequestDetailResponse toDetailResponse(UUID projectId, PullRequest pr, GitHubApiClient.PullRequestInfo githubInfo, List<GitHubApiClient.GitHubComment> comments) {
        List<GatewayDiffAnalysisClient.ApiChangeRecord> bcs = currentBreakingChanges(projectId, pr.getId());

        List<BreakingChangeResponse> bcResponses = bcs.stream()
                .map(change -> BreakingChangeResponse.builder()
                        .id(parseUuid(change.id()))
                        .type(change.changeType())
                        .severity(toSeverity(change.changeDegree()).name())
                        .apiEndpoint(change.endpointUrl())
                        .description(change.description())
                        .recommendation(null)
                        .affectedServices(change.serviceName() == null ? List.of() : List.of(change.serviceName()))
                        .diffSnippet(change.filePath())
                        .build())
                .toList();

        // ⚠️ REVIEW LATER: criticalServices sourced from dependency mapper — returns
        // empty list for now
        DependencyImpactResponse dependencyImpact = DependencyImpactResponse.builder()
                .totalAffectedServices(pr.getTotalAffectedServices() != null ? pr.getTotalAffectedServices() : 0)
                .criticalServices(List.of())
                .estimatedBlastRadius(pr.getEstimatedBlastRadius() != null ? pr.getEstimatedBlastRadius().name() : null)
                .build();

        LLMAnalysisResponse llmAnalysis = LLMAnalysisResponse.builder()
                .summary(pr.getLlmSummary())
                .confidence(pr.getLlmConfidence())
                .suggestedActions(pr.getLlmSuggestedActions() != null ? new java.util.ArrayList<>(pr.getLlmSuggestedActions()) : List.of())
                .build();

        PullRequestDetailResponse response = PullRequestDetailResponse.builder()
                .id(pr.getId())
                .repositoryId(pr.getRepo().getId())
                .repositoryName(pr.getRepo().getName())
                .repositoryFullName(pr.getRepo().getFullName())
                .prNumber(pr.getPrNumber())
                .title(pr.getTitle())
                .description(pr.getDescription())
                .author(pr.getAuthor())
                .sourceBranch(pr.getSourceBranch())
                .targetBranch(pr.getTargetBranch())
                .status(pr.getStatus().name())
                .analysisStatus(pr.getAnalysisStatus().name())
                .analysisStartedAt(pr.getAnalysisStartedAt())
                .analysisCompletedAt(pr.getAnalysisCompletedAt())
                .breakingChanges(bcResponses)
                .dependencyImpact(dependencyImpact)
                .llmAnalysis(llmAnalysis)
                .build();
        
        if (githubInfo != null) {
            try {
                java.lang.reflect.Field draftField = response.getClass().getDeclaredField("isDraft");
                draftField.setAccessible(true);
                draftField.set(response, githubInfo.isDraft());
                
                java.lang.reflect.Field authorUrlField = response.getClass().getDeclaredField("authorUrl");
                authorUrlField.setAccessible(true);
                authorUrlField.set(response, githubInfo.userHtmlUrl());
            } catch (Exception e) {}
        }
        
        if (comments != null) {
            List<GitHubCommentResponse> mappedComments = comments.stream().map(c -> GitHubCommentResponse.builder()
                .author(c.userLogin())
                .authorUrl(c.userHtmlUrl())
                .avatarUrl(c.userAvatarUrl())
                .body(c.body())
                .createdAt(c.createdAt())
                .build()).toList();
            try {
                java.lang.reflect.Field commentsField = response.getClass().getDeclaredField("githubComments");
                commentsField.setAccessible(true);
                commentsField.set(response, mappedComments);
            } catch (Exception e) {}
        }
        return response;
    }

    private List<GatewayDiffAnalysisClient.ApiChangeRecord> currentBreakingChanges(UUID prId) {
        return analysisRunRepository.findFirstByPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(prId)
                .filter(run -> run.getStatus() == AnalysisStatus.COMPLETED)
                .map(run -> gatewayDiffClient.getApiChangesByAnalysis(run.getId()).stream()
                        .filter(change -> "major".equalsIgnoreCase(change.changeDegree()))
                        .toList())
                .orElse(List.of());
    }

    private List<GatewayDiffAnalysisClient.ApiChangeRecord> currentBreakingChanges(UUID projectId, UUID prId) {
        return analysisRunRepository.findFirstByProjectIdAndPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(projectId, prId)
                .filter(run -> run.getStatus() == AnalysisStatus.COMPLETED)
                .map(run -> gatewayDiffClient.getApiChangesByAnalysis(run.getId()).stream()
                        .filter(change -> "major".equalsIgnoreCase(change.changeDegree()))
                        .toList())
                .orElse(List.of());
    }

    private static Severity toSeverity(String changeDegree) {
        if ("major".equalsIgnoreCase(changeDegree)) {
            return Severity.HIGH;
        }
        if ("minor".equalsIgnoreCase(changeDegree)) {
            return Severity.LOW;
        }
        return Severity.MEDIUM;
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private PRCommentResponse toCommentResponse(PRComment comment) {
        return PRCommentResponse.builder()
                .commentId(comment.getId())
                .content(comment.getContent())
                .authorId(comment.getAuthorId())
                .createdAt(comment.getCreatedAt())
                .build();
    }
}
