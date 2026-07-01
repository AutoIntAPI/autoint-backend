package io.autoint.service.pullrequest.workflow.analysis;

import java.util.UUID;

import io.autoint.entity.Project;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.Repo;

public record PullRequestAnalysisDispatchContext(PullRequestAnalysisRun run, Project project, PullRequest pr, Repo repo,
		UUID projectId, String token, UUID fixId) {
	public PullRequestAnalysisDispatchContext withFixId(UUID fixId) {
		return new PullRequestAnalysisDispatchContext(run, project, pr, repo, projectId, token, fixId);
	}
}
