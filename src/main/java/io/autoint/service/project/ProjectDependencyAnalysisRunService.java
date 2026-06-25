package io.autoint.service.project;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.entity.Project;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.service.gateway.GatewayAnalyzeAsyncClient;
import io.autoint.service.pullrequest.workflow.GitHubRepoAccessTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectDependencyAnalysisRunService {
    private final ProjectDependencyAnalysisRunRepository runRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRepoAttachmentRepository projectAttachmentRepository;
    private final GatewayAnalyzeAsyncClient gatewayAnalyzeAsyncClient;
    private final GitHubRepoAccessTokenProvider tokenProvider;

    @Transactional
    public ProjectDependencyAnalysisRun create(UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new io.autoint.exception.NotFoundException("Project not found: " + projectId));

        ProjectDependencyAnalysisRun run = ProjectDependencyAnalysisRun.builder()
                .analysisRunId(UUID.randomUUID())
                .project(project)
                .build();

        List<GatewayAnalyzeAsyncClient.AsyncRepo> repos = projectAttachmentRepository.findReposByProjectId(projectId).stream()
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
                                projectId, repo.getId(), repo.getFullName(), ex.getMessage());
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();


        if (repos.isEmpty()) {
            log.debug("No GitHub App repos to dispatch for async analysis. projectId={}", projectId);
            throw new IllegalStateException("No repos to dispatch for async analysis. projectId=" + projectId);
        }

        // run 
        run =runRepository.save(run);
        try {
            gatewayAnalyzeAsyncClient.submitAsyncAnalysis(
                    new GatewayAnalyzeAsyncClient.AsyncAnalyzeRequest(
                            run.getAnalysisRunId(),
                            repos,
                            project.getId().toString()));
        } catch (RuntimeException ex) {
            log.warn(
                    "Failed to dispatch async dependency analysis. analysisRunId={}, projectId={}, repoCount={}, reason={}",
                    run.getAnalysisRunId(),
                    project.getId(),
                    repos.size(),
                    ex.getMessage());
        }
        return run;
    }

    @Transactional(readOnly = true)
    public ProjectDependencyAnalysisRun find(UUID analysisRunId) {
        return runRepository.findById(analysisRunId).orElse(null);
    }
}
