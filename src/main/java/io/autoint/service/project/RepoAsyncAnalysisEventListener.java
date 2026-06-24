package io.autoint.service.project;

import io.autoint.entity.Repo;
import io.autoint.enums.RepoProvider;
import io.autoint.event.ReposAsyncAnalysisRequestedEvent;
import io.autoint.service.gateway.GatewayAnalyzeAsyncClient;
import io.autoint.service.pullrequest.workflow.GitHubRepoAccessTokenProvider;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listens for {@link ReposAsyncAnalysisRequestedEvent} published after repo attachments commit,
 * then dispatches async dependency-mapper analysis for each newly-attached GitHub App repo.
 *
 * <p>Only repos connected via a GitHub App installation are sent — PAT repos are skipped.
 * Runs asynchronously after transaction commit so the attach response is never delayed.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class RepoAsyncAnalysisEventListener {

    private final GatewayAnalyzeAsyncClient gatewayAnalyzeAsyncClient;
    private final GitHubRepoAccessTokenProvider tokenProvider;
    private final ProjectDependencyAnalysisRunService analysisRunService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    public void onReposAsyncAnalysisRequested(ReposAsyncAnalysisRequestedEvent event) {
        List<GatewayAnalyzeAsyncClient.AsyncRepo> asyncRepos = event.getRepos().stream()
                .filter(this::isGitHubAppRepo)
                .map(repo -> {
                    try {
                        String token = tokenProvider.resolveAccessToken(repo).accessToken();
                        return new GatewayAnalyzeAsyncClient.AsyncRepo(
                                repo.getId().toString(),
                                repo.getFullName(),
                                repo.getRepositoryUrl(),
                                token,
                                repo.getDefaultBranch());
                    } catch (Exception ex) {
                        log.warn("Skipping repo in async analysis dispatch — could not resolve token. "
                                + "projectId={}, repoId={}, repoFullName={}, reason={}",
                                event.getProjectId(), repo.getId(), repo.getFullName(), ex.getMessage());
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();

        if (asyncRepos.isEmpty()) {
            log.debug("No GitHub App repos to dispatch for async analysis. projectId={}", event.getProjectId());
            return;
        }

        var analysisRun = analysisRunService.create(event.getProjectId());
        try {
            gatewayAnalyzeAsyncClient.submitAsyncAnalysis(
                    new GatewayAnalyzeAsyncClient.AsyncAnalyzeRequest(
                            analysisRun.getAnalysisRunId(),
                            asyncRepos,
                            event.getProjectId().toString()));
        } catch (RuntimeException ex) {
            log.warn(
                    "Failed to dispatch async dependency analysis. analysisRunId={}, projectId={}, repoCount={}, reason={}",
                    analysisRun.getAnalysisRunId(),
                    event.getProjectId(),
                    asyncRepos.size(),
                    ex.getMessage());
        }
    }

    /**
     * Returns true only for GitHub repos connected via a GitHub App installation.
     * PAT repos (no installation) are excluded.
     */
    private boolean isGitHubAppRepo(Repo repo) {
        return repo.getProvider() == RepoProvider.GITHUB && repo.getGithubInstallation() != null;
    }
}
