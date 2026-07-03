package io.autoint.service.project;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.autoint.dto.project.DependencyGraphResponse;
import io.autoint.dto.project.DependencyGraphResponse.DependencyGraphEdgeResponse;
import io.autoint.dto.project.DependencyGraphResponse.DependencyGraphNodeResponse;
import io.autoint.dto.project.DependencyGraphResponse.DependencyGraphSummaryResponse;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.gateway.GatewayDependencyMapperClient;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ServiceSummary;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProjectDependencyGraphService {
    private final AuthorizationService authorizationService;
    private final ProjectRepository projectRepository;
    private final ProjectDependencyAnalysisRunRepository runRepository;
    private final ProjectRepoAttachmentRepository attachmentRepository;
    private final GatewayDependencyMapperClient dependencyMapperClient;
    private final TransactionTemplate transactionTemplate;

    @Async
    public CompletableFuture<DependencyGraphResponse> getGraphAsync(UUID projectId, UUID callerId) {
        GraphSnapshot snapshot = loadSnapshot(projectId, callerId);
        return CompletableFuture.completedFuture(buildGraph(projectId, snapshot));
    }

    @Async
    public CompletableFuture<DependencyGraphResponse> getGraphAsync(
            UUID projectId, UUID analysisRunId, UUID callerId) {
        GraphSnapshot snapshot = loadSnapshot(projectId, analysisRunId, callerId);
        return CompletableFuture.completedFuture(buildGraph(projectId, snapshot));
    }

    private DependencyGraphResponse buildGraph(UUID projectId, GraphSnapshot snapshot) {
        GatewayDependencyMapperClient.DependencyDashboard dashboard = dependencyMapperClient
                .getProjectDashboard(projectId, snapshot.run().analysisRunId());
        List<ServiceSummary> services = dashboard.services() != null ? dashboard.services() : List.of();
        Map<String, Repo> reposByServiceId = matchServicesToRepos(services, snapshot.repos());
        Set<String> serviceIds = new HashSet<>();
        services.forEach(service -> {
            if (service.id() != null && !service.id().isBlank()) {
                serviceIds.add(service.id());
            }
        });

        Map<String, Long> endpointsCountByService = new HashMap<>();
        if (dashboard.apis() != null) {
            dashboard.apis().forEach(api -> {
                if (api.serviceId() != null) {
                    endpointsCountByService.merge(api.serviceId(), 1L, Long::sum);
                }
            });
        }

        List<DependencyGraphNodeResponse> nodes = services.stream()
                .filter(service -> serviceIds.contains(service.id()))
                .map(service -> {
                    Repo repo = reposByServiceId.get(service.id());
                    return DependencyGraphNodeResponse.builder()
                            .id(service.id())
                            .label(service.name() == null || service.name().isBlank()
                                    ? fallbackRepoName(service)
                                    : service.name())
                            .repoId(repo != null ? repo.getId().toString() : service.repositoryId())
                            .repoName(repo != null ? repo.getFullName() : fallbackRepoName(service))
                            .endpointsCount(endpointsCountByService.getOrDefault(service.id(), 0L).intValue())
                            .build();
                })
                .toList();

        Set<String> edgeIds = new HashSet<>();
        List<DependencyGraphEdgeResponse> edges = (dashboard.apiCalls() != null ? dashboard.apiCalls()
                : List.<GatewayDependencyMapperClient.DashboardApiCall>of()).stream()
                .filter(call -> call.serviceFromId() != null && call.serviceToId() != null
                        && serviceIds.contains(call.serviceFromId()) && serviceIds.contains(call.serviceToId()))
                .map(call -> {
                    String edgeId = call.serviceFromId() + "-" + call.serviceToId();
                    if (!edgeIds.add(edgeId)) {
                        return null;
                    }
                    return DependencyGraphEdgeResponse.builder()
                            .id(edgeId)
                            .source(call.serviceFromId())
                            .target(call.serviceToId())
                            .build();
                })
                .filter(edge -> edge != null)
                .toList();

        GraphRunSnapshot run = snapshot.run();
        return DependencyGraphResponse.builder()
                .analysisRunId(run.analysisRunId())
                .status(run.status())
                .progressPercentage(run.progressPercentage())
                .repoCount(run.repoCount())
                .summary(DependencyGraphSummaryResponse.builder()
                        .totalServices(dashboard.summary() == null ? services.size() : dashboard.summary().totalServices())
                        .endpointsCount(dashboard.summary() == null
                                ? (dashboard.apis() == null ? 0 : dashboard.apis().size())
                                : dashboard.summary().endpointsCount())
                        .endpointCallsCount(dashboard.summary() == null
                                ? (dashboard.apiCalls() == null ? 0 : dashboard.apiCalls().size())
                                : dashboard.summary().endpointCallsCount())
                        .build())
                .nodes(nodes)
                .edges(edges)
                .build();
    }

    private GraphSnapshot loadSnapshot(UUID projectId, UUID callerId) {
        return transactionTemplate.execute(status -> {
            authorizationService.requireRole(callerId, projectId,
                    ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
            projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
            ProjectDependencyAnalysisRun run = runRepository
                    .findFirstByProjectIdAndCurrentTrueAndStatusOrderByCreatedAtDesc(projectId,
                            AnalysisStatus.COMPLETED)
                    .orElseThrow(() -> new NotFoundException(
                            "No completed dependency analysis exists for project: " + projectId));
            List<Repo> repos = attachmentRepository.findReposByProjectId(projectId);
            return new GraphSnapshot(toRunSnapshot(run), repos);
        });
    }

    private GraphSnapshot loadSnapshot(UUID projectId, UUID analysisRunId, UUID callerId) {
        return transactionTemplate.execute(status -> {
            authorizationService.requireRole(callerId, projectId,
                    ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
            projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
            ProjectDependencyAnalysisRun run = runRepository.findWithProjectByAnalysisRunId(analysisRunId)
                    .filter(candidate -> candidate.getProject().getId().equals(projectId))
                    .orElseThrow(() -> new NotFoundException(
                            "Dependency analysis run not found for project: " + analysisRunId));
            if (run.getStatus() != AnalysisStatus.COMPLETED) {
                throw new NotFoundException("Completed dependency analysis run not found: " + analysisRunId);
            }
            List<Repo> repos = attachmentRepository.findReposByProjectId(projectId);
            return new GraphSnapshot(toRunSnapshot(run), repos);
        });
    }

    private GraphRunSnapshot toRunSnapshot(ProjectDependencyAnalysisRun run) {
        return new GraphRunSnapshot(
                run.getAnalysisRunId(),
                run.getStatus().name(),
                run.getProgressPercentage(),
                run.getRepoCount());
    }

    private DependencyGraphResponse emptyGraph(GraphRunSnapshot run) {
        return DependencyGraphResponse.builder()
                .analysisRunId(run.analysisRunId())
                .status(run.status())
                .progressPercentage(run.progressPercentage())
                .repoCount(run.repoCount())
                .summary(DependencyGraphSummaryResponse.builder()
                        .totalServices(0)
                        .endpointsCount(0)
                        .endpointCallsCount(0)
                        .build())
                .nodes(List.of())
                .edges(List.of())
                .build();
    }

    private String fallbackRepoName(ServiceSummary service) {
        if (service.repositoryUrl() == null || service.repositoryUrl().isBlank()) {
            return "Unknown repository";
        }
        return repositoryFullName(service.repositoryUrl());
    }

    private Map<String, Repo> matchServicesToRepos(List<ServiceSummary> services, List<Repo> repos) {
        Map<String, Repo> reposById = new HashMap<>();
        Map<String, Repo> reposByUrl = new HashMap<>();
        Map<String, Repo> reposByFullName = new HashMap<>();
        for (Repo repo : repos) {
            reposById.put(repo.getId().toString(), repo);
            if (repo.getRepositoryUrl() != null) {
                reposByUrl.put(normalize(repo.getRepositoryUrl()), repo);
            }
            if (repo.getFullName() != null) {
                reposByFullName.put(repo.getFullName().toLowerCase(Locale.ROOT), repo);
            }
        }

        Map<String, Repo> result = new HashMap<>();
        for (ServiceSummary service : services) {
            Repo repo = null;
            if (service.repositoryId() != null) {
                repo = reposById.get(service.repositoryId());
            }
            if (repo == null && service.repositoryUrl() != null) {
                repo = reposByUrl.get(normalize(service.repositoryUrl()));
            }
            if (repo == null && service.repositoryUrl() != null) {
                repo = reposByFullName.get(repositoryFullName(service.repositoryUrl()));
            }
            if (repo != null) {
                result.put(service.id(), repo);
            }
        }
        return result;
    }

    private String normalize(String url) {
        String normalized = url.trim().toLowerCase(Locale.ROOT);
        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(0, normalized.length() - 4);
        }
        return normalized.replace("https://", "")
                .replace("http://", "")
                .replace("git@", "")
                .replace("github.com:", "github.com/");
    }

    private String repositoryFullName(String url) {
        String normalized = normalize(url);
        int githubIndex = normalized.indexOf("github.com/");
        if (githubIndex >= 0) {
            return normalized.substring(githubIndex + "github.com/".length());
        }
        return normalized;
    }

    private record GraphSnapshot(GraphRunSnapshot run, List<Repo> repos) {
    }

    private record GraphRunSnapshot(UUID analysisRunId, String status, Integer progressPercentage, Integer repoCount) {
    }
}
