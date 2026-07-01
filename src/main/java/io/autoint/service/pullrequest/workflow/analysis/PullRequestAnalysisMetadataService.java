package io.autoint.service.pullrequest.workflow.analysis;

import org.springframework.stereotype.Service;

import io.autoint.service.integration.client.GitHubApiClient;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PullRequestAnalysisMetadataService {
	private final GitHubApiClient gitHubApiClient;

	public GitHubApiClient.PullRequestInfo fetch(PullRequestAnalysisDispatchContext context) {
		return gitHubApiClient.fetchPullRequestMetadata(
				context.repo().getFullName(), context.pr().getPrNumber(), context.token());
	}
}
