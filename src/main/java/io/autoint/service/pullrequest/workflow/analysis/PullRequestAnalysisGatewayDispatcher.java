package io.autoint.service.pullrequest.workflow.analysis;

import java.util.List;

import org.springframework.stereotype.Service;

import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.integration.client.GitHubApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PullRequestAnalysisGatewayDispatcher {
	private final GatewayDiffAnalysisClient gatewayClient;
	private final PullRequestAnalysisRequestFactory requestFactory;

	public GatewayDiffAnalysisClient.DiffAnalyzeResponse submit(
			PullRequestAnalysisDispatchContext context,
			GitHubApiClient.PullRequestInfo info,
			List<GatewayDiffAnalysisClient.RelatedRepository> relatedRepositories) {
		log.info(
				"Resolved PR analysis payload. runId={}, repoFullName={}, baseBranch={}, headBranch={}, relatedRepoCount={}",
				context.run().getId(), context.repo().getFullName(), info.baseBranch(), info.headBranch(),
				relatedRepositories.size());
		GatewayDiffAnalysisClient.DiffAnalyzeRequest request =
				requestFactory.build(context, info, relatedRepositories);
		GatewayDiffAnalysisClient.DiffAnalyzeResponse response = gatewayClient.submit(request);
		validate(response);
		return response;
	}

	private void validate(GatewayDiffAnalysisClient.DiffAnalyzeResponse response) {
		if (response == null || response.analysisId() == null || response.analysisId().isBlank()) {
			throw new IllegalStateException("Gateway analysis response did not include an analysis id.");
		}
	}
}
