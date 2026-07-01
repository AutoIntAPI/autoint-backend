package io.autoint.service.pullrequest.workflow;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.entity.Project;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.enums.RepoStatus;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.service.gateway.GatewayCallbackUrlFactory;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.gateway.WorkflowCapabilityService;
import io.autoint.service.integration.client.GitHubApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PullRequestAnalysisWorkflowService {
	private final AnalysisRunPersistenceService persistenceService;
	private final GatewayDiffAnalysisClient gatewayClient;
	private final GatewayCallbackUrlFactory callbackUrlFactory;
	private final WorkflowCapabilityService capabilityService;
	private final ProjectRepoAttachmentRepository attachmentRepository;
	private final GitHubRepoTokenResolver tokenResolver;
	private final GitHubApiClient gitHubApiClient;
	private final ApplicationEventPublisher eventPublisher;
	private final TaskExecutor taskExecutor;

	public AnalysisRunResponse queue(UUID projectId, PullRequest pr, UUID callerId, AnalysisTrigger trigger) {
		PullRequestAnalysisRun run = persistenceService.create(projectId, pr.getId(), callerId, trigger);
		log.info("Queued PR analysis workflow. runId={}, projectId={}, prId={}, repoId={}, prNumber={}, trigger={}",
				run.getId(), projectId, pr.getId(), pr.getRepo().getId(), pr.getPrNumber(), trigger);
		return persistenceService.toResponse(run);
	}

	public AnalysisRunResponse queueAndDispatchAsync(
			UUID projectId, PullRequest pr, UUID callerId, AnalysisTrigger trigger) {
		AnalysisRunResponse run = queue(projectId, pr, callerId, trigger);
		taskExecutor.execute(() -> dispatchAsync(run.getId()));
		return run;
	}

	@Async
	public void dispatchAsync(UUID runId) {
		// TODO THIS SHOULD BE NEW ROW IN TABLE
		UUID fixId = UUID.randomUUID();
		PullRequestAnalysisRun run = persistenceService.requireDetailed(runId);
		PullRequest pr = run.getPullRequest();
		UUID projectId = run.getProject().getId();

		log.info(
				"Starting PR analysis workflow. runId={}, projectId={}, fixId={}, prId={}, repoId={}, prNumber={}, trigger={}",
				run.getId(), projectId, fixId, pr.getId(), pr.getRepo().getId(), pr.getPrNumber(), run.getTrigger());
		try {

			capabilityService.requireAnalysis();

			if (!persistenceService.tryMarkDispatched(run.getId())) {
				log.info("Skipping PR analysis dispatch because run was already claimed. runId={}", run.getId());
				return;
			}

			DispatchContext context = loadDispatchContext(run.getId(), fixId);

			GitHubApiClient.PullRequestInfo info = fetchPullRequestInfo(context);

			List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories = resolveRelatedRepositories(
					context.projectId(), context.repo().getId());

			GatewayDiffAnalysisClient.DiffAnalyzeResponse response = submitAnalysisRequest(context, info,
					relatedRepositories);

			publishDispatched(context, response.analysisId());
		} catch (RuntimeException ex) {
			persistenceService.markFailed(run.getId(), "DISPATCH_FAILED", ex.getMessage());

			log.warn("PR analysis dispatch failed. runId={}, prId={}, repoFullName={}, exceptionType={}, reason={}",
					run.getId(), pr.getId(), pr.getRepo().getFullName(),
					ex.getClass().getSimpleName(), ex.getMessage(), ex);
		}
	}

	private DispatchContext loadDispatchContext(UUID runId, UUID fixId) {
		PullRequestAnalysisRun run = persistenceService.requireDetailed(runId);
		Project project = run.getProject();
		PullRequest pr = run.getPullRequest();
		Repo repo = pr.getRepo();
		String token = tokenResolver.resolveAccessToken(repo);
		return new DispatchContext(run, project, pr, repo, project.getId(), token, fixId);
	}

	private GitHubApiClient.PullRequestInfo fetchPullRequestInfo(DispatchContext context) {
		return gitHubApiClient.fetchPullRequestMetadata(
				context.repo().getFullName(), context.pr().getPrNumber(), context.token());
	}

	private List<GatewayDiffAnalysisClient.RelatedRepository> resolveRelatedRepositories(
			UUID projectId, UUID sourceRepoId) {
		return attachmentRepository.findReposByProjectId(projectId).stream()
				.filter(related -> !related.getId().equals(sourceRepoId))
				.filter(this::isUsableRelatedRepository)
				.map(this::toRelatedRepository)
				.toList();
	}

	private boolean isUsableRelatedRepository(Repo repo) {
		return repo.getStatus() == RepoStatus.CONNECTED || repo.getStatus() == RepoStatus.SCANNING;
	}

	private GatewayDiffAnalysisClient.RelatedRepository toRelatedRepository(Repo repo) {
		String relatedToken = tokenResolver.resolveAccessToken(repo);
		return new GatewayDiffAnalysisClient.RelatedRepository(
				repo.getId().toString(),
				repo.getFullName(),
				repo.getRepositoryUrl(),
				relatedToken,
				repo.getDefaultBranch());
	}

	private void logResolvedPayload(DispatchContext context, GitHubApiClient.PullRequestInfo info,
			List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories) {
		log.info(
				"Resolved PR analysis payload. runId={}, repoFullName={}, baseBranch={}, headBranch={}, relatedRepoCount={}",
				context.run().getId(), context.repo().getFullName(), info.baseBranch(), info.headBranch(),
				relatedRepositories.size());
	}

	private GatewayDiffAnalysisClient.DiffAnalyzeResponse submitAnalysisRequest(
			DispatchContext context, GitHubApiClient.PullRequestInfo info,
			List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories) {
		GatewayDiffAnalysisClient.DiffAnalyzeRequest request = buildAnalysisRequest(context, info, relatedRepositories);
		GatewayDiffAnalysisClient.DiffAnalyzeResponse response = gatewayClient.submit(request);
		validateGatewayResponse(response);
		return response;
	}

	private GatewayDiffAnalysisClient.DiffAnalyzeRequest buildAnalysisRequest(
			DispatchContext context, GitHubApiClient.PullRequestInfo info,
			List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories) {
		Project project = context.project();
		PullRequest pr = context.pr();
		Repo repo = context.repo();
		return new GatewayDiffAnalysisClient.DiffAnalyzeRequest(
				info.diffUrl(),
				context.token(),
				buildPullRequestMetadata(pr, repo, info),
				relatedRepositories,
				context.projectId(),
				context.run().getId(),
				context.fixId(),
				callbackUrlFactory.pullRequestAnalysis(context.run().getId()),
				project.getAnalysisInstructions(),
				project.getPreferredReviewStyle(),
				project.isIncludeSecurityReview(),
				project.isAutomaticFix());
	}

	private GatewayDiffAnalysisClient.PullRequestMetadata buildPullRequestMetadata(
			PullRequest pr, Repo repo, GitHubApiClient.PullRequestInfo info) {
		return new GatewayDiffAnalysisClient.PullRequestMetadata(
				String.valueOf(pr.getPrNumber()),
				info.title(),
				repo.getFullName(),
				repo.getRepositoryUrl(),
				info.baseBranch(),
				info.headBranch(),
				info.headSha(),
				info.statusesUrl());
	}

	private void validateGatewayResponse(GatewayDiffAnalysisClient.DiffAnalyzeResponse response) {
		if (response == null || response.analysisId() == null || response.analysisId().isBlank()) {
			throw new IllegalStateException("Gateway analysis response did not include an analysis id.");
		}
	}

	private void publishDispatched(DispatchContext context, String analysisId) {
		log.info("PR analysis dispatched to gateway. runId={}, prId={}, analysisId={}",
				context.run().getId(), context.pr().getId(), analysisId);
		eventPublisher.publishEvent(new PRAnalysisQueuedEvent(
				context.pr().getId(), context.repo().getId(), context.run().getId(), false));
	}

	private record DispatchContext(PullRequestAnalysisRun run, Project project, PullRequest pr, Repo repo,
			UUID projectId, String token, UUID fixId) {
	}
}
