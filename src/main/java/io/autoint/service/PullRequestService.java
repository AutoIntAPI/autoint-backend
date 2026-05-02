package io.autoint.service;

import io.autoint.constant.PRConstants;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.Severity;
import io.autoint.enums.UserRoleName;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.event.PRApprovedEvent;
import io.autoint.event.PRBlockedEvent;
import io.autoint.event.PRCommentAddedEvent;
import io.autoint.exception.AnalysisAlreadyInProgressException;
import io.autoint.exception.BreakingChangeAcknowledgmentRequiredException;
import io.autoint.exception.ConnectedRepoNotFoundException;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.PullRequestNotFoundException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.AddPRCommentRequest;
import io.autoint.model.dto.request.AnalyzePRRequest;
import io.autoint.model.dto.request.ApprovePRRequest;
import io.autoint.model.dto.request.BlockPRRequest;
import io.autoint.model.dto.request.PRListParams;
import io.autoint.model.dto.response.AnalysisStatusResponse;
import io.autoint.model.dto.response.AnalyzeQueuedResponse;
import io.autoint.model.dto.response.BreakingChangeResponse;
import io.autoint.model.dto.response.DependencyImpactResponse;
import io.autoint.model.dto.response.LLMAnalysisResponse;
import io.autoint.model.dto.response.PRApprovalResponse;
import io.autoint.model.dto.response.PRCommentResponse;
import io.autoint.model.dto.response.PullRequestDetailResponse;
import io.autoint.model.dto.response.PullRequestSummaryResponse;
import io.autoint.model.entity.BreakingChange;
import io.autoint.model.entity.ConnectedRepo;
import io.autoint.model.entity.PRComment;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.User;
import io.autoint.repository.BreakingChangeRepository;
import io.autoint.repository.ConnectedRepoRepository;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.PRCommentRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PullRequestService {

    private final PullRequestRepository pullRequestRepository;
    private final ConnectedRepoRepository connectedRepoRepository;
    private final BreakingChangeRepository breakingChangeRepository;
    private final PRCommentRepository prCommentRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public PullRequestService(PullRequestRepository pullRequestRepository,
                              ConnectedRepoRepository connectedRepoRepository,
                              BreakingChangeRepository breakingChangeRepository,
                              PRCommentRepository prCommentRepository,
                              OrganizationMemberRepository organizationMemberRepository,
                              UserRepository userRepository,
                              ApplicationEventPublisher eventPublisher) {
        this.pullRequestRepository = pullRequestRepository;
        this.connectedRepoRepository = connectedRepoRepository;
        this.breakingChangeRepository = breakingChangeRepository;
        this.prCommentRepository = prCommentRepository;
        this.organizationMemberRepository = organizationMemberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<PullRequestSummaryResponse> listPullRequests(UUID repoId, UUID callerId, PRListParams params) {
        ConnectedRepo repo = findRepo(repoId);
        assertOrgMember(repo.getOrganizationId(), callerId);

        List<PullRequest> prs = pullRequestRepository.findByConnectedRepoId(repoId);

        return prs.stream()
            .filter(pr -> params == null || params.getStatus() == null || pr.getStatus() == params.getStatus())
            .filter(pr -> params == null || params.getAnalysisStatus() == null || pr.getAnalysisStatus() == params.getAnalysisStatus())
            .filter(pr -> {
                if (params == null || params.getHasBreakingChanges() == null) return true;
                boolean hasBreaking = !breakingChangeRepository.findByPullRequestId(pr.getId()).isEmpty();
                return hasBreaking == params.getHasBreakingChanges();
            })
            .filter(pr -> {
                if (params == null || params.getSeverity() == null) return true;
                return breakingChangeRepository.findByPullRequestId(pr.getId()).stream()
                    .anyMatch(bc -> bc.getSeverity() == params.getSeverity());
            })
            .filter(pr -> params == null || params.getAuthor() == null || params.getAuthor().isBlank()
                || pr.getAuthor().equalsIgnoreCase(params.getAuthor().trim()))
            .filter(pr -> params == null || params.getDateFrom() == null || !pr.getCreatedAt().isBefore(params.getDateFrom()))
            .filter(pr -> params == null || params.getDateTo() == null || !pr.getCreatedAt().isAfter(params.getDateTo()))
            .sorted(buildComparator(params))
            .map(this::toSummaryResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public PullRequestDetailResponse getPullRequest(UUID prId, UUID callerId) {
        PullRequest pr = findPullRequest(prId);
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);
        return toDetailResponse(pr);
    }

    @Transactional
    public AnalyzeQueuedResponse analyzePullRequest(UUID prId, UUID callerId, AnalyzePRRequest req) {
        PullRequest pr = findPullRequest(prId);
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);

        boolean forceReanalyze = req != null && Boolean.TRUE.equals(req.getForceReanalyze());

        if (pr.getAnalysisStatus() == AnalysisStatus.IN_PROGRESS && !forceReanalyze) {
            throw new AnalysisAlreadyInProgressException(
                "Analysis is already in progress for this pull request. Use forceReanalyze=true to override.");
        }

        UUID jobId = UUID.randomUUID();
        pr.setAnalysisStatus(AnalysisStatus.PENDING);
        pr.setAnalysisJobId(jobId);
        pullRequestRepository.save(pr);

        // ⚠️ REVIEW LATER: queue_pr_analysis_job not yet implemented — job is published as an event only
        eventPublisher.publishEvent(new PRAnalysisQueuedEvent(prId, pr.getConnectedRepo().getId(), jobId, forceReanalyze));

        // ⚠️ REVIEW LATER: estimatedCompletionTime — estimation logic not yet implemented — fixed 5-minute placeholder
        Instant estimatedCompletion = Instant.now().plus(PRConstants.ANALYSIS_ESTIMATED_MINUTES, ChronoUnit.MINUTES);

        return AnalyzeQueuedResponse.builder()
            .message("Pull request queued for analysis.")
            .analysisJobId(jobId)
            .estimatedCompletionTime(estimatedCompletion)
            .build();
    }

    @Transactional(readOnly = true)
    public AnalysisStatusResponse getAnalysisStatus(UUID prId, UUID callerId) {
        PullRequest pr = findPullRequest(prId);
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);

        // ⚠️ REVIEW LATER: real-time progress tracking not yet implemented — progress is a static mapping by status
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
        assertIsAdmin(caller);

        PullRequest pr = findPullRequest(prId);
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);

        boolean hasBreakingChanges = !breakingChangeRepository.findByPullRequestId(prId).isEmpty();
        if (hasBreakingChanges && !Boolean.TRUE.equals(req.getAcknowledgeBreakingChanges())) {
            throw new BreakingChangeAcknowledgmentRequiredException(
                "This PR has breaking changes. Set acknowledgeBreakingChanges=true to confirm approval.");
        }

        Instant now = Instant.now();
        pr.setApprovedBy(callerId);
        pr.setApprovedAt(now);
        pr.setApprovalComment(req.getComment());
        pullRequestRepository.save(pr);

        // ⚠️ REVIEW LATER: post_github_comment, update_pr_status, send_approval_notification not yet implemented
        eventPublisher.publishEvent(new PRApprovedEvent(prId, pr.getConnectedRepo().getId(), callerId));

        String approverName = caller.getFirstName() != null
            ? caller.getFirstName() + " " + (caller.getLastName() != null ? caller.getLastName() : "")
            : caller.getUsername();

        return PRApprovalResponse.builder()
            .message("Pull request approved successfully.")
            .approvedBy(approverName.trim())
            .approvedAt(now)
            .build();
    }

    @Transactional
    public void blockPullRequest(UUID prId, UUID callerId, BlockPRRequest req) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        PullRequest pr = findPullRequest(prId);
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);

        Instant now = Instant.now();
        pr.setBlockedBy(callerId);
        pr.setBlockedAt(now);
        pr.setBlockReason(req.getReason());
        pullRequestRepository.save(pr);

        // ⚠️ REVIEW LATER: post_github_comment and update_pr_status not yet implemented
        eventPublisher.publishEvent(new PRBlockedEvent(prId, pr.getConnectedRepo().getId(), callerId, req.getReason()));
    }

    @Transactional
    public PRCommentResponse addComment(UUID prId, UUID callerId, AddPRCommentRequest req) {
        PullRequest pr = findPullRequest(prId);
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);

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
        assertOrgMember(pr.getConnectedRepo().getOrganizationId(), callerId);

        return prCommentRepository.findByPullRequestIdOrderByCreatedAtAsc(prId)
            .stream()
            .map(this::toCommentResponse)
            .toList();
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private PullRequest findPullRequest(UUID prId) {
        return pullRequestRepository.findById(prId)
            .orElseThrow(() -> new PullRequestNotFoundException("Pull request not found: " + prId));
    }

    private ConnectedRepo findRepo(UUID repoId) {
        return connectedRepoRepository.findById(repoId)
            .orElseThrow(() -> new ConnectedRepoNotFoundException("Connected repository not found: " + repoId));
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    private void assertIsAdmin(User user) {
        if (user.getRoles() == null || !user.getRoles().contains(UserRoleName.ADMIN)) {
            throw new ForbiddenActionException("Only admins can perform this action.");
        }
    }

    private void assertOrgMember(UUID orgId, UUID userId) {
        if (!organizationMemberRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    private Comparator<PullRequest> buildComparator(PRListParams params) {
        String sortBy = (params == null || params.getSortBy() == null || params.getSortBy().isBlank())
            ? "createdAt" : params.getSortBy().trim();
        boolean desc = params == null || params.getSortOrder() == null
            || !params.getSortOrder().equalsIgnoreCase("asc");

        Comparator<PullRequest> comparator = switch (sortBy) {
            case "updatedAt" -> Comparator.comparing(PullRequest::getUpdatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "prNumber" -> Comparator.comparing(PullRequest::getPrNumber, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparing(PullRequest::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };

        return desc ? comparator.reversed() : comparator;
    }

    private PullRequestSummaryResponse toSummaryResponse(PullRequest pr) {
        List<BreakingChange> bcs = breakingChangeRepository.findByPullRequestId(pr.getId());
        String highestSeverity = bcs.stream()
            .map(BreakingChange::getSeverity)
            .max(Comparator.comparingInt(Severity::ordinal))
            .map(Severity::name)
            .orElse(null);

        return PullRequestSummaryResponse.builder()
            .id(pr.getId())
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

    private PullRequestDetailResponse toDetailResponse(PullRequest pr) {
        List<BreakingChange> bcs = breakingChangeRepository.findByPullRequestId(pr.getId());

        List<BreakingChangeResponse> bcResponses = bcs.stream()
            .map(bc -> BreakingChangeResponse.builder()
                .id(bc.getId())
                .type(bc.getType().name())
                .severity(bc.getSeverity().name())
                .apiEndpoint(bc.getApiEndpoint())
                .description(bc.getDescription())
                .recommendation(bc.getRecommendation())
                .affectedServices(bc.getAffectedServices())
                .diffSnippet(bc.getDiffSnippet())
                .build())
            .toList();

        // ⚠️ REVIEW LATER: criticalServices sourced from dependency mapper — returns empty list for now
        DependencyImpactResponse dependencyImpact = DependencyImpactResponse.builder()
            .totalAffectedServices(pr.getTotalAffectedServices() != null ? pr.getTotalAffectedServices() : 0)
            .criticalServices(List.of())
            .estimatedBlastRadius(pr.getEstimatedBlastRadius() != null ? pr.getEstimatedBlastRadius().name() : null)
            .build();

        LLMAnalysisResponse llmAnalysis = LLMAnalysisResponse.builder()
            .summary(pr.getLlmSummary())
            .confidence(pr.getLlmConfidence())
            .suggestedActions(pr.getLlmSuggestedActions() != null ? pr.getLlmSuggestedActions() : List.of())
            .build();

        return PullRequestDetailResponse.builder()
            .id(pr.getId())
            .repositoryId(pr.getConnectedRepo().getId())
            .repositoryName(pr.getConnectedRepo().getName())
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
