package io.autoint.service.pullrequest.workflow;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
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
	private final io.autoint.service.gateway.GatewayCallbackUrlFactory callbackUrlFactory;
	private final WorkflowCapabilityService capabilityService;
	private final ProjectRepoAttachmentRepository attachmentRepository;
	private final GitHubRepoTokenResolver tokenResolver;
	private final GitHubApiClient gitHubApiClient;
	private final ApplicationEventPublisher eventPublisher;

	public AnalysisRunResponse queue(UUID projectId, PullRequest pr, UUID callerId, AnalysisTrigger trigger) {
		PullRequestAnalysisRun run = persistenceService.create(projectId, pr.getId(), callerId, trigger);
		log.info("Queued PR analysis workflow. runId={}, projectId={}, prId={}, repoId={}, prNumber={}, trigger={}",
				run.getId(), projectId, pr.getId(), pr.getRepo().getId(), pr.getPrNumber(), trigger);
		return persistenceService.toResponse(run);
	}

	@Async
	public void dispatchAsync(UUID runId) {
		// TODO THIS SHOULD BE NEW ROW IN TABLE 
		UUID fixId = UUID.randomUUID();
		PullRequestAnalysisRun run = persistenceService.requireDetailed(runId);
		PullRequest pr = run.getPullRequest();
		UUID projectId = run.getProject().getId();
		log.info("Starting PR analysis workflow. runId={}, projectId={}, fixId={}, prId={}, repoId={}, prNumber={}, trigger={}",
				run.getId(), projectId, fixId, pr.getId(), pr.getRepo().getId(), pr.getPrNumber(), run.getTrigger());
		try {
			capabilityService.requireAnalysis();
			run = persistenceService.requireDetailed(run.getId());
			Project project = run.getProject();
			Repo repo = run.getPullRequest().getRepo();
			String token = tokenResolver.resolveAccessToken(repo);
			log.info("Resolved access token for PR analysis workflow. runId={}, repoFullName={}",
					run.getId(), repo.getFullName());
			GitHubApiClient.PullRequestInfo info = gitHubApiClient.fetchPullRequestMetadata(
					repo.getFullName(), pr.getPrNumber(), token);
            List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories =
                    attachmentRepository.findReposByProjectId(projectId).stream()
                    .filter(related -> !related.getId().equals(repo.getId()))
                    .filter(related -> related.getStatus() == RepoStatus.CONNECTED
                            || related.getStatus() == RepoStatus.SCANNING)
                    .map(related -> {
                        String relatedToken = tokenResolver.resolveAccessToken(related);
                        return new GatewayDiffAnalysisClient.RelatedRepository(
                                related.getId().toString(),
                                related.getFullName(),
                                related.getRepositoryUrl(),
                                relatedToken,
                                related.getDefaultBranch());
                    }).toList();
            log.info(
                    "Resolved PR analysis payload. runId={}, repoFullName={}, baseBranch={}, headBranch={}, relatedRepoCount={}",
                    run.getId(), repo.getFullName(), info.baseBranch(), info.headBranch(),
                    relatedRepositories.size());
            GatewayDiffAnalysisClient.DiffAnalyzeRequest request = new GatewayDiffAnalysisClient.DiffAnalyzeRequest(
                    info.diffUrl(),
                    token,
					new GatewayDiffAnalysisClient.PullRequestMetadata(
                            String.valueOf(pr.getPrNumber()), info.title(),
                            repo.getFullName(), repo.getRepositoryUrl(),
                            info.baseBranch(), info.headBranch(), info.headSha(),
                            info.statusesUrl()),
                    relatedRepositories, projectId, run.getId(), fixId,
					callbackUrlFactory.pullRequestAnalysis(run.getId()),
					project.getAnalysisInstructions(),
                    project.getPreferredReviewStyle(),
                    project.isIncludeSecurityReview());
			GatewayDiffAnalysisClient.DiffAnalyzeResponse response = gatewayClient.submit(request);
			if (response == null || response.analysisId() == null || response.analysisId().isBlank()) {
				throw new IllegalStateException("Gateway analysis response did not include an analysis id.");
			}
			persistenceService.markDispatched(run.getId());
			log.info("PR analysis dispatched to gateway. runId={}, prId={}, analysisId={}",
					run.getId(), pr.getId(), response.analysisId());
			eventPublisher.publishEvent(
					new PRAnalysisQueuedEvent(pr.getId(), repo.getId(), run.getId(), false));
		} catch (RuntimeException ex) {
			persistenceService.markFailed(run.getId(), "DISPATCH_FAILED", ex.getMessage());
			log.warn("PR analysis dispatch failed. runId={}, prId={}, repoFullName={}, exceptionType={}, reason={}",
					run.getId(), pr.getId(), pr.getRepo().getFullName(),
					ex.getClass().getSimpleName(), ex.getMessage(), ex);
		}
	}
}
