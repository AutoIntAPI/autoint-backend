package io.autoint.service.pullrequest.workflow;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.event.PRAnalysisQueuedEvent;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.gateway.WorkflowCapabilityService;
import io.autoint.service.integration.client.GitHubApiClient;
import io.autoint.service.pullrequest.workflow.analysis.PullRequestAnalysisDispatchContext;
import io.autoint.service.pullrequest.workflow.analysis.PullRequestAnalysisDispatchContextLoader;
import io.autoint.service.pullrequest.workflow.analysis.PullRequestAnalysisFixReservationService;
import io.autoint.service.pullrequest.workflow.analysis.PullRequestAnalysisGatewayDispatcher;
import io.autoint.service.pullrequest.workflow.analysis.PullRequestAnalysisMetadataService;
import io.autoint.service.pullrequest.workflow.analysis.PullRequestAnalysisRelatedRepositoryResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PullRequestAnalysisWorkflowService {
	private final AnalysisRunPersistenceService persistenceService;
	private final WorkflowCapabilityService capabilityService;
	private final ApplicationEventPublisher eventPublisher;
	private final TaskExecutor taskExecutor;
	private final FixRunPersistenceService fixRunPersistenceService;
	private final PullRequestAnalysisDispatchContextLoader contextLoader;
	private final PullRequestAnalysisFixReservationService fixReservationService;
	private final PullRequestAnalysisMetadataService metadataService;
	private final PullRequestAnalysisRelatedRepositoryResolver relatedRepositoryResolver;
	private final PullRequestAnalysisGatewayDispatcher gatewayDispatcher;

	private AnalysisRunResponse queue(UUID projectId, PullRequest pr, UUID callerId, AnalysisTrigger trigger) {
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
	private void dispatchAsync(UUID runId) {
		PullRequestAnalysisRun run = persistenceService.requireDetailed(runId);
		PullRequest pr = run.getPullRequest();
		UUID projectId = run.getProject().getId();
		UUID fixId = null;

		try {

			capabilityService.requireAnalysis();

			if (!persistenceService.tryMarkDispatched(run.getId())) {
				log.info("Skipping PR analysis dispatch because run was already claimed. runId={}", run.getId());
				return;
			}

			log.info(
					"Starting PR analysis workflow. runId={}, projectId={}, fixId={}, prId={}, repoId={}, prNumber={}, trigger={}",
					run.getId(), projectId, fixId, pr.getId(), pr.getRepo().getId(), pr.getPrNumber(),
					run.getTrigger());

			PullRequestAnalysisDispatchContext context = contextLoader.load(run.getId());
			fixId = fixReservationService.reserveIfAutomatic(context);
			context = context.withFixId(fixId);

			GitHubApiClient.PullRequestInfo info = metadataService.fetch(context);

			List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories = relatedRepositoryResolver.resolve(
					context.projectId(), context.repo().getId());

			GatewayDiffAnalysisClient.DiffAnalyzeResponse response = gatewayDispatcher.submit(context, info,
					relatedRepositories);

			publishDispatched(context, response.analysisId());
		} catch (RuntimeException ex) {
			persistenceService.markFailed(run.getId(), "DISPATCH_FAILED", ex.getMessage());
			if (fixId != null) {
				fixRunPersistenceService.fail(fixId, "ANALYSIS_DISPATCH_FAILED", ex.getMessage());
			}

			log.warn("PR analysis dispatch failed. runId={}, prId={}, repoFullName={}, exceptionType={}, reason={}",
					run.getId(), pr.getId(), pr.getRepo().getFullName(),
					ex.getClass().getSimpleName(), ex.getMessage(), ex);
		}
	}

	private void publishDispatched(PullRequestAnalysisDispatchContext context, String analysisId) {
		log.info("PR analysis dispatched to gateway. runId={}, prId={}, analysisId={}",
				context.run().getId(), context.pr().getId(), analysisId);
		eventPublisher.publishEvent(new PRAnalysisQueuedEvent(
				context.pr().getId(), context.repo().getId(), context.run().getId(), false));
	}
}
