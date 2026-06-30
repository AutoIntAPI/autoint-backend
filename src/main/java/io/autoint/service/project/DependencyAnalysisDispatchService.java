package io.autoint.service.project;

import io.autoint.entity.Repo;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.service.gateway.GatewayAnalyzeAsyncClient;
import io.autoint.service.pullrequest.workflow.GitHubRepoTokenResolver;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DependencyAnalysisDispatchService {
    private final ProjectDependencyAnalysisRunService runService;
    private final ProjectRepoAttachmentRepository projectAttachmentRepository;
    private final GatewayAnalyzeAsyncClient gatewayAnalyzeAsyncClient;
    private final io.autoint.service.gateway.GatewayCallbackUrlFactory callbackUrlFactory;
    private final GitHubRepoTokenResolver tokenResolver;

    @Async
    public void dispatchAsync(UUID analysisRunId) {
        try {
            UUID projectId = runService.getProjectId(analysisRunId);
            List<Repo> projectRepos = projectAttachmentRepository.findReposByProjectId(projectId);
            if (projectRepos.isEmpty()) {
                runService.markCompletedEmpty(analysisRunId);
                return;
            }

            runService.markInProgress(analysisRunId);
            List<GatewayAnalyzeAsyncClient.AsyncRepo> repos = projectRepos.stream()
                    .map(repo -> toAsyncRepo(projectId, repo))
                    .filter(Objects::nonNull)
                    .toList();

            if (repos.isEmpty()) {
                throw new IllegalStateException("No repos could be prepared for async dependency analysis.");
            }

            gatewayAnalyzeAsyncClient.submitAsyncAnalysisFireAndForget(
                    new GatewayAnalyzeAsyncClient.AsyncAnalyzeRequest(
                            analysisRunId,
                            repos,
                            projectId.toString(),
                            callbackUrlFactory.dependencyAnalysis(analysisRunId)));
        } catch (RuntimeException ex) {
            log.warn("Failed to dispatch dependency analysis. analysisRunId={}, reason={}",
                    analysisRunId, ex.getMessage(), ex);
            runService.markDispatchFailed(analysisRunId, ex);
        }
    }

    private GatewayAnalyzeAsyncClient.AsyncRepo toAsyncRepo(UUID projectId, Repo repo) {
        try {
            String token = tokenResolver.resolveAccessToken(repo);
            return new GatewayAnalyzeAsyncClient.AsyncRepo(
                    repo.getId().toString(),
                    repo.getFullName(),
                    repo.getRepositoryUrl(),
                    token,
                    repo.getDefaultBranch());
        } catch (RuntimeException ex) {
            log.warn("Skipping repo in dependency analysis dispatch. projectId={}, repoId={}, repoFullName={}, reason={}",
                    projectId, repo.getId(), repo.getFullName(), ex.getMessage());
            return null;
        }
    }
}
