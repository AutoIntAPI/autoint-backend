package io.autoint.service.pullrequest.workflow.analysis;

import org.springframework.stereotype.Service;

import io.autoint.entity.Project;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.Repo;
import io.autoint.service.pullrequest.workflow.AnalysisRunPersistenceService;
import io.autoint.service.pullrequest.workflow.GitHubRepoTokenResolver;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PullRequestAnalysisDispatchContextLoader {
	private final AnalysisRunPersistenceService persistenceService;
	private final GitHubRepoTokenResolver tokenResolver;

	public PullRequestAnalysisDispatchContext load(java.util.UUID runId) {
		PullRequestAnalysisRun run = persistenceService.requireDetailed(runId);
		Project project = run.getProject();
		PullRequest pr = run.getPullRequest();
		Repo repo = pr.getRepo();
		String token = tokenResolver.resolveAccessToken(repo);
		return new PullRequestAnalysisDispatchContext(run, project, pr, repo, project.getId(), token, null);
	}
}
