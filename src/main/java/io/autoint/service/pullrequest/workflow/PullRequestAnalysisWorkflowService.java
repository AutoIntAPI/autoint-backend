package io.autoint.service.pullrequest.workflow;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.entity.Project;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.enums.RepoStatus;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.exception.GatewayServiceException;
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
	private final WorkflowCapabilityService capabilityService;
	private final ProjectRepoAttachmentRepository attachmentRepository;
	private final GitHubRepoTokenResolver tokenResolver;
	private final GitHubApiClient gitHubApiClient;
	private final ApplicationEventPublisher eventPublisher;

	public AnalysisRunResponse start(UUID projectId, PullRequest pr, UUID callerId, AnalysisTrigger trigger) {
		capabilityService.requireAnalysis();
		PullRequestAnalysisRun run = persistenceService.create(projectId, pr.getId(), callerId, trigger);
		// TODO THIS SHOULD BE NEW ROW IN TABLE 
		UUID fixId = UUID.randomUUID();
		log.info("Starting PR analysis workflow. runId={}, projectId={}, fixId={}, prId={}, repoId={}, prNumber={}, trigger={}",
				run.getId(), projectId, fixId, pr.getId(), pr.getRepo().getId(), pr.getPrNumber(), trigger);
		try {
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
                    relatedRepositories, projectId, run.getId(), fixId, project.getAnalysisInstructions(),
                    project.getPreferredReviewStyle(),
                    project.isIncludeSecurityReview());
			GatewayDiffAnalysisClient.DiffAnalyzeResponse response = gatewayClient.submit(request);
			if (response == null || response.analysisId() == null || response.analysisId().isBlank()) {
				throw new IllegalStateException("Gateway analysis response did not include an analysis id.");
			}
			persistenceService.markDispatched(run.getId(), response.analysisId());
			log.info("PR analysis dispatched to gateway. runId={}, prId={}, analysisId={}",
					run.getId(), pr.getId(), response.analysisId());
			eventPublisher.publishEvent(
					new PRAnalysisQueuedEvent(pr.getId(), repo.getId(), run.getId(), false));
			return persistenceService.toResponse(persistenceService.require(run.getId()));
		} catch (RuntimeException ex) {
			persistenceService.markFailed(run.getId(), "DISPATCH_FAILED", ex.getMessage());
			log.warn("PR analysis dispatch failed. runId={}, prId={}, repoFullName={}, exceptionType={}, reason={}",
					run.getId(), pr.getId(), pr.getRepo().getFullName(),
					ex.getClass().getSimpleName(), ex.getMessage(), ex);
			if (ex instanceof GatewayServiceException gatewayException) {
				throw new GatewayServiceException(gatewayException.getStatus(),
						gatewayException.getMessage() + " Analysis run: " + run.getId());
			}
			throw ex;
		}
	}
}
