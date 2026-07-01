package io.autoint.service.pullrequest.workflow.analysis;

import java.util.List;

import org.springframework.stereotype.Service;

import io.autoint.entity.Project;
import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.service.gateway.GatewayCallbackUrlFactory;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.integration.client.GitHubApiClient;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PullRequestAnalysisRequestFactory {
	private final GatewayCallbackUrlFactory callbackUrlFactory;

	public GatewayDiffAnalysisClient.DiffAnalyzeRequest build(
			PullRequestAnalysisDispatchContext context,
			GitHubApiClient.PullRequestInfo info,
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
}
