package io.autoint.service.project;

import io.autoint.dto.project.ProjectDashboardResponse;
import io.autoint.dto.project.ProjectDashboardResponse.DependencyRun;
import io.autoint.dto.project.ProjectDashboardResponse.ImpactedService;
import io.autoint.dto.project.ProjectDashboardResponse.RecentPrScan;
import io.autoint.dto.project.ProjectDashboardResponse.Summary;
import io.autoint.dto.project.ProjectDashboardResponse.TrendPoint;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.entity.PullRequest;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.gateway.GatewayDependencyMapperClient;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ApiCall;
import io.autoint.service.gateway.GatewayDependencyMapperClient.DashboardApi;
import io.autoint.service.gateway.GatewayDependencyMapperClient.DashboardApiCall;
import io.autoint.service.gateway.GatewayDependencyMapperClient.DependencyDashboard;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ServiceApi;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ServiceSummary;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.gateway.GatewayDiffAnalysisClient.ApiChangeRecord;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProjectDashboardService {
    private static final DateTimeFormatter TREND_DAY_FORMAT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final int RECENT_SCAN_LIMIT = 6;
    private static final int IMPACTED_SERVICE_LIMIT = 5;

    private final AuthorizationService authorizationService;
    private final ProjectRepository projectRepository;
    private final ProjectRepoAttachmentRepository attachmentRepository;
    private final PullRequestRepository pullRequestRepository;
    private final PullRequestAnalysisRunRepository analysisRunRepository;
    private final ProjectDependencyAnalysisRunRepository dependencyRunRepository;
    private final GatewayDependencyMapperClient dependencyMapperClient;
    private final GatewayDiffAnalysisClient diffAnalysisClient;

    @Transactional(readOnly = true)
    public ProjectDashboardResponse getDashboard(UUID projectId, UUID callerId) {
        authorizationService.requireRole(callerId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
        projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));

        List<String> warnings = new ArrayList<>();
        List<Repo> repos = attachmentRepository.findReposByProjectId(projectId);
        List<PullRequest> pullRequests = pullRequestRepository.findByProjectId(projectId);
        List<PullRequestAnalysisRun> recentRuns = analysisRunRepository.findTop100ByProjectIdOrderByCreatedAtDesc(projectId);
        List<PullRequestAnalysisRun> openCurrentRuns =
                analysisRunRepository.findCurrentCompletedOpenPrRunsByProjectId(projectId);
        ProjectDependencyAnalysisRun dependencyRun =
                dependencyRunRepository.findFirstByProjectIdOrderByCreatedAtDesc(projectId).orElse(null);

        Map<UUID, List<ApiChangeRecord>> changesByRunId = new HashMap<>();
        List<ApiChangeRecord> openBreakingChanges = new ArrayList<>();
        for (PullRequestAnalysisRun run : openCurrentRuns) {
            List<ApiChangeRecord> breakingChanges = currentBreakingChanges(run, warnings, changesByRunId);
            openBreakingChanges.addAll(breakingChanges);
        }

        DependencySnapshot dependencySnapshot = loadDependencySnapshot(projectId, repos, warnings);
        ImpactSnapshot impactSnapshot = buildImpactSnapshot(openCurrentRuns, changesByRunId, dependencySnapshot);

        Summary summary = Summary.builder()
                .totalRepos(repos.size())
                .totalServices(dependencySnapshot.servicesById().size())
                .endpointsCount(dependencySnapshot.endpointCount())
                .endpointCallsCount(dependencySnapshot.endpointCallCount())
                .openPrs((int) pullRequests.stream().filter(pr -> pr.getStatus() == PRStatus.OPEN).count())
                .breakingChanges(openBreakingChanges.size())
                .affectedServices(impactSnapshot.affectedServiceIds().size())
                .build();

        return ProjectDashboardResponse.builder()
                .summary(summary)
                .dependencyRun(toDependencyRun(dependencyRun))
                .trend(buildTrend(recentRuns, warnings, changesByRunId))
                .impactedServices(impactSnapshot.impactedServices())
                .recentPrScans(buildRecentPrScans(recentRuns, warnings, changesByRunId))
                .warnings(warnings.stream().distinct().toList())
                .build();
    }

    private DependencySnapshot loadDependencySnapshot(UUID projectId, List<Repo> repos, List<String> warnings) {
        if (repos.isEmpty()) {
            return DependencySnapshot.empty();
        }
        try {
            DependencyDashboard dashboard = dependencyMapperClient.getProjectDashboard(projectId);
            List<ServiceSummary> services = dashboard.services() == null ? List.of() : dashboard.services();
            List<DashboardApi> dashboardApis = dashboard.apis() == null ? List.of() : dashboard.apis();
            List<DashboardApiCall> dashboardApiCalls = dashboard.apiCalls() == null ? List.of() : dashboard.apiCalls();
            Map<String, Repo> reposByServiceId = matchServicesToRepos(services, repos);
            Map<String, ServiceSummary> servicesById = new LinkedHashMap<>();
            Map<String, List<ServiceApi>> apisByServiceId = new HashMap<>();
            Map<String, List<ApiCall>> callsByApiId = new HashMap<>();

            for (ServiceSummary service : services) {
                if (service.id() == null || service.id().isBlank()) {
                    continue;
                }
                servicesById.put(service.id(), service);
            }

            for (DashboardApi api : dashboardApis) {
                if (api.id() == null || api.id().isBlank() || api.serviceId() == null || api.serviceId().isBlank()) {
                    continue;
                }
                apisByServiceId.computeIfAbsent(api.serviceId(), ignored -> new ArrayList<>())
                        .add(new ServiceApi(api.id(), api.method(), api.endpoint()));
            }

            for (DashboardApiCall call : dashboardApiCalls) {
                if (call.id() == null || call.id().isBlank() || call.apiId() == null || call.apiId().isBlank()) {
                    continue;
                }
                callsByApiId.computeIfAbsent(call.apiId(), ignored -> new ArrayList<>())
                        .add(new ApiCall(call.id(), call.serviceFromId(), call.serviceToId(), null));
            }

            return new DependencySnapshot(servicesById, reposByServiceId, apisByServiceId, callsByApiId,
                    dashboard.summary() == null ? dashboardApis.size() : dashboard.summary().endpointsCount(),
                    dashboard.summary() == null ? dashboardApiCalls.size() : dashboard.summary().endpointCallsCount());
        } catch (Exception ex) {
            warnings.add("Dependency mapper data could not be loaded.");
            return DependencySnapshot.empty();
        }
    }

    private ImpactSnapshot buildImpactSnapshot(
            List<PullRequestAnalysisRun> openRuns,
            Map<UUID, List<ApiChangeRecord>> changesByRunId,
            DependencySnapshot dependencySnapshot) {
        Map<String, MutableImpact> impacts = new HashMap<>();
        Set<String> affectedServiceIds = new LinkedHashSet<>();

        for (PullRequestAnalysisRun run : openRuns) {
            for (ApiChangeRecord change : majorChanges(changesByRunId.getOrDefault(run.getId(), List.of()))) {
                Set<String> targetServiceIds = resolveChangedServiceIds(change, dependencySnapshot);
                Set<String> impactedIds = resolveAffectedServiceIds(targetServiceIds, change, dependencySnapshot);
                if (impactedIds.isEmpty()) {
                    impactedIds = targetServiceIds;
                }
                for (String serviceId : impactedIds) {
                    if (serviceId == null || serviceId.isBlank()) {
                        continue;
                    }
                    affectedServiceIds.add(serviceId);
                    MutableImpact impact = impacts.computeIfAbsent(serviceId, id -> new MutableImpact());
                    impact.breakingChanges++;
                    if (run.getPullRequest() != null) {
                        impact.openPrIds.add(run.getPullRequest().getId());
                    }
                }
            }
        }

        List<ImpactedService> impactedServices = impacts.entrySet().stream()
                .sorted(Comparator
                        .<Map.Entry<String, MutableImpact>>comparingInt(entry -> entry.getValue().breakingChanges)
                        .reversed()
                        .thenComparing(entry -> displayServiceName(entry.getKey(), dependencySnapshot)))
                .limit(IMPACTED_SERVICE_LIMIT)
                .map(entry -> toImpactedService(entry.getKey(), entry.getValue(), dependencySnapshot))
                .toList();
        return new ImpactSnapshot(affectedServiceIds, impactedServices);
    }

    private Set<String> resolveChangedServiceIds(ApiChangeRecord change, DependencySnapshot snapshot) {
        Set<String> serviceIds = new LinkedHashSet<>();
        if (change.serviceName() != null && !change.serviceName().isBlank()) {
            String normalized = change.serviceName().trim();
            snapshot.servicesById().forEach((id, service) -> {
                if (normalized.equalsIgnoreCase(service.name())) {
                    serviceIds.add(id);
                }
            });
        }
        snapshot.apisByServiceId().forEach((serviceId, apis) -> {
            boolean matches = apis.stream().anyMatch(api -> sameEndpoint(api, change));
            if (matches) {
                serviceIds.add(serviceId);
            }
        });
        return serviceIds;
    }

    private Set<String> resolveAffectedServiceIds(
            Set<String> targetServiceIds,
            ApiChangeRecord change,
            DependencySnapshot snapshot) {
        Set<String> affected = new LinkedHashSet<>();
        if (targetServiceIds.isEmpty()) {
            return affected;
        }
        snapshot.apisByServiceId().forEach((serviceId, apis) -> {
            if (!targetServiceIds.contains(serviceId)) {
                return;
            }
            apis.stream()
                    .filter(api -> sameEndpoint(api, change))
                    .forEach(api -> snapshot.callsByApiId().getOrDefault(api.id(), List.of()).forEach(call -> {
                        if (call.serviceFromId() != null && !call.serviceFromId().isBlank()
                                && snapshot.servicesById().containsKey(call.serviceFromId())) {
                            affected.add(call.serviceFromId());
                        }
                    }));
        });
        return affected;
    }

    private boolean sameEndpoint(ServiceApi api, ApiChangeRecord change) {
        if (api.endpoint() == null || change.endpointUrl() == null) {
            return false;
        }
        boolean endpointMatches = normalizeEndpoint(api.endpoint()).equals(normalizeEndpoint(change.endpointUrl()));
        boolean methodMatches = change.method() == null || change.method().isBlank()
                || api.method() == null || api.method().isBlank()
                || api.method().equalsIgnoreCase(change.method());
        return endpointMatches && methodMatches;
    }

    private List<TrendPoint> buildTrend(
            List<PullRequestAnalysisRun> recentRuns,
            List<String> warnings,
            Map<UUID, List<ApiChangeRecord>> changesByRunId) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        Map<LocalDate, TrendBucket> buckets = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            buckets.put(today.minusDays(i), new TrendBucket());
        }

        for (PullRequestAnalysisRun run : recentRuns) {
            if (run.getCreatedAt() == null) {
                continue;
            }
            LocalDate day = run.getCreatedAt().atZone(zone).toLocalDate();
            TrendBucket bucket = buckets.get(day);
            if (bucket == null) {
                continue;
            }
            bucket.scans++;
            if (run.getStatus() == AnalysisStatus.COMPLETED) {
                bucket.breakingChanges += currentBreakingChanges(run, warnings, changesByRunId).size();
            }
        }

        return buckets.entrySet().stream()
                .map(entry -> TrendPoint.builder()
                        .day(entry.getKey().format(TREND_DAY_FORMAT))
                        .scans(entry.getValue().scans)
                        .breakingChanges(entry.getValue().breakingChanges)
                        .build())
                .toList();
    }

    private List<RecentPrScan> buildRecentPrScans(
            List<PullRequestAnalysisRun> recentRuns,
            List<String> warnings,
            Map<UUID, List<ApiChangeRecord>> changesByRunId) {
        return recentRuns.stream()
                .limit(RECENT_SCAN_LIMIT)
                .map(run -> {
                    PullRequest pr = run.getPullRequest();
                    Repo repo = pr == null ? null : pr.getRepo();
                    return RecentPrScan.builder()
                            .analysisRunId(run.getId())
                            .prId(pr == null ? null : pr.getId())
                            .prNumber(pr == null || pr.getPrNumber() == null ? null : String.valueOf(pr.getPrNumber()))
                            .title(pr == null ? null : pr.getTitle())
                            .repositoryName(repo == null ? null : repo.getName())
                            .repositoryFullName(repo == null ? null : repo.getFullName())
                            .author(pr == null ? null : pr.getAuthor())
                            .status(run.getStatus().name())
                            .breakingChanges(run.getStatus() == AnalysisStatus.COMPLETED
                                    ? currentBreakingChanges(run, warnings, changesByRunId).size()
                                    : 0)
                            .createdAt(run.getCreatedAt())
                            .completedAt(run.getCompletedAt())
                            .build();
                })
                .toList();
    }

    private List<ApiChangeRecord> currentBreakingChanges(
            PullRequestAnalysisRun run,
            List<String> warnings,
            Map<UUID, List<ApiChangeRecord>> changesByRunId) {
        if (run == null || run.getStatus() != AnalysisStatus.COMPLETED) {
            return List.of();
        }
        return majorChanges(changesByRunId.computeIfAbsent(run.getId(), runId -> {
            try {
                return diffAnalysisClient.getApiChangesByAnalysis(runId);
            } catch (Exception ex) {
                warnings.add("Some diff-engine breaking change data could not be loaded.");
                return List.of();
            }
        }));
    }

    private List<ApiChangeRecord> majorChanges(List<ApiChangeRecord> changes) {
        return changes.stream()
                .filter(change -> "major".equalsIgnoreCase(change.changeDegree()))
                .toList();
    }

    private DependencyRun toDependencyRun(ProjectDependencyAnalysisRun run) {
        if (run == null) {
            return null;
        }
        return DependencyRun.builder()
                .analysisRunId(run.getAnalysisRunId())
                .status(run.getStatus().name())
                .progressPercentage(run.getProgressPercentage())
                .repoCount(run.getRepoCount())
                .startedAt(run.getStartedAt())
                .completedAt(run.getCompletedAt())
                .createdAt(run.getCreatedAt())
                .errorMessage(run.getErrorMessage())
                .build();
    }

    private ImpactedService toImpactedService(String serviceId, MutableImpact impact, DependencySnapshot snapshot) {
        ServiceSummary service = snapshot.servicesById().get(serviceId);
        Repo repo = snapshot.reposByServiceId().get(serviceId);
        return ImpactedService.builder()
                .serviceId(serviceId)
                .name(displayServiceName(serviceId, snapshot))
                .repoName(repo == null ? null : repo.getFullName())
                .breakingChanges(impact.breakingChanges)
                .openPrs(impact.openPrIds.size())
                .status(repo == null || repo.getStatus() == null ? "UNKNOWN" : repo.getStatus().name())
                .build();
    }

    private String displayServiceName(String serviceId, DependencySnapshot snapshot) {
        ServiceSummary service = snapshot.servicesById().get(serviceId);
        if (service != null && service.name() != null && !service.name().isBlank()) {
            return service.name();
        }
        Repo repo = snapshot.reposByServiceId().get(serviceId);
        if (repo != null && repo.getName() != null) {
            return repo.getName();
        }
        return serviceId;
    }

    private Map<String, Repo> matchServicesToRepos(List<ServiceSummary> services, List<Repo> repos) {
        Map<String, Repo> reposById = new HashMap<>();
        Map<String, Repo> reposByUrl = new HashMap<>();
        Map<String, Repo> reposByFullName = new HashMap<>();
        for (Repo repo : repos) {
            reposById.put(repo.getId().toString(), repo);
            if (repo.getRepositoryUrl() != null) {
                reposByUrl.put(normalizeRepo(repo.getRepositoryUrl()), repo);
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
                repo = reposByUrl.get(normalizeRepo(service.repositoryUrl()));
            }
            if (repo == null && service.repositoryUrl() != null) {
                repo = reposByFullName.get(repositoryFullName(service.repositoryUrl()));
            }
            if (repo != null && service.id() != null && !service.id().isBlank()) {
                result.put(service.id(), repo);
            }
        }
        return result;
    }

    private String normalizeRepo(String url) {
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
        String normalized = normalizeRepo(url);
        int githubIndex = normalized.indexOf("github.com/");
        if (githubIndex >= 0) {
            return normalized.substring(githubIndex + "github.com/".length());
        }
        return normalized;
    }

    private String normalizeEndpoint(String endpoint) {
        String normalized = endpoint.trim().toLowerCase(Locale.ROOT);
        if (!normalized.startsWith("/")) {
            normalized = "/" + normalized;
        }
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private record DependencySnapshot(
            Map<String, ServiceSummary> servicesById,
            Map<String, Repo> reposByServiceId,
            Map<String, List<ServiceApi>> apisByServiceId,
            Map<String, List<ApiCall>> callsByApiId,
            int endpointCount,
            int endpointCallCount) {
        static DependencySnapshot empty() {
            return new DependencySnapshot(Map.of(), Map.of(), Map.of(), Map.of(), 0, 0);
        }
    }

    private record ImpactSnapshot(Set<String> affectedServiceIds, List<ImpactedService> impactedServices) {
    }

    private static class MutableImpact {
        private int breakingChanges;
        private final Set<UUID> openPrIds = new HashSet<>();
    }

    private static class TrendBucket {
        private int scans;
        private int breakingChanges;
    }
}
