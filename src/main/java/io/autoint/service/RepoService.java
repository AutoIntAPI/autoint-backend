package io.autoint.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import io.autoint.constant.RepoConstants;
import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.RepoConnectedEvent;
import io.autoint.event.RepoDisconnectedEvent;
import io.autoint.event.RepoReconnectedEvent;
import io.autoint.event.RepoUpdatedEvent;
import io.autoint.event.WebhookRefreshedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InvalidRepoCredentialsException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.exception.ProjectRepoLinkNotFoundException;
import io.autoint.exception.RepoAlreadyConnectedException;
import io.autoint.exception.RepoNotConnectedException;
import io.autoint.exception.RepoNotFoundException;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.dto.response.ConnectRepoResponse;
import io.autoint.model.dto.response.RepoDetailResponse;
import io.autoint.model.dto.response.RepoSettingsResponse;
import io.autoint.model.dto.response.RepoSummaryResponse;
import io.autoint.model.entity.OrganizationMember;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectRepo;
import io.autoint.model.entity.Repo;
import io.autoint.repository.BreakingChangeRepository;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepoRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class RepoService {

    private final RepoRepository repoRepository;
    private final ProjectRepoRepository projectRepoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final BreakingChangeRepository breakingChangeRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepository projectRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final String webhookBaseUrl;
    // ⚠️ REVIEW LATER: extract GitHubApiClient into its own @Component for testability and reuse
    private final RestClient githubRestClient;

    public RepoService(RepoRepository repoRepository,
                       ProjectRepoRepository projectRepoRepository,
                       PullRequestRepository pullRequestRepository,
                       BreakingChangeRepository breakingChangeRepository,
                       OrganizationMemberRepository organizationMemberRepository,
                       ProjectMemberRepository projectMemberRepository,
                       ProjectRepository projectRepository,
                       ApplicationEventPublisher eventPublisher,
                       @Value("${autoint.webhook.base-url:http://localhost:8080}") String webhookBaseUrl) {
        this.repoRepository = repoRepository;
        this.projectRepoRepository = projectRepoRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.breakingChangeRepository = breakingChangeRepository;
        this.organizationMemberRepository = organizationMemberRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.projectRepository = projectRepository;
        this.eventPublisher = eventPublisher;
        this.webhookBaseUrl = webhookBaseUrl;
        this.githubRestClient = RestClient.builder()
                .baseUrl("https://api.github.com")
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    // ── Public methods ────────────────────────────────────────────────────────

    @Transactional
    public ConnectRepoResponse connectRepo(UUID projectId, UUID callerId, ConnectRepoRequest req) {
        // ⚠️ REVIEW LATER: authorization checks not yet implemented
        Project project = findProject(projectId);
        UUID orgId = project.getOrganization().getId();
        String normalizedFullName = extractFullName(req.getRepositoryUrl());

        if (projectRepoRepository.existsByProjectIdAndRepoFullName(projectId, normalizedFullName)) {
            throw new RepoAlreadyConnectedException(
                    "A repository with this full name is already connected in this project: " + normalizedFullName);
        }

        // Validate the repository exists on GitHub and the token has access.
        // The returned data takes precedence over request values where GitHub is the source of truth.
        // ⚠️ REVIEW LATER: transaction is held open during this HTTP call — consider moving validation
        //                   to a pre-flight step outside @Transactional for better connection-pool hygiene.
        GitHubRepoInfo ghRepo = fetchGitHubRepo(normalizedFullName, req.getAccessToken());

        String webhookSecret = (req.getWebhookSecret() != null && !req.getWebhookSecret().isBlank())
                ? req.getWebhookSecret()
                : UUID.randomUUID().toString();

        String webhookPath = req.getProvider() == RepoProvider.GITHUB
                ? RepoConstants.WEBHOOK_BASE_PATH_GITHUB
                : RepoConstants.WEBHOOK_BASE_PATH_GITLAB;

        boolean autoAnalyze = req.getAutoAnalyze() == null || req.getAutoAnalyze();

        // Use GitHub as the source of truth for repositoryUrl and defaultBranch.
        // The caller's defaultBranch overrides GitHub's value only when explicitly provided.
        String resolvedDefaultBranch = (req.getDefaultBranch() != null && !req.getDefaultBranch().isBlank())
                ? req.getDefaultBranch().trim()
                : ghRepo.defaultBranch();

        Repo repo = Repo.builder()
                .organizationId(orgId)
                .name(ghRepo.name())
                .fullName(normalizedFullName)
                .repositoryUrl(ghRepo.htmlUrl())
                .provider(req.getProvider())
                // ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — stored as plain string for now
                .accessToken(req.getAccessToken())
                .webhookSecret(webhookSecret)
                .webhookUrl(webhookBaseUrl + webhookPath)
                .webhookStatus(WebhookStatus.ACTIVE)
                .status(autoAnalyze ? RepoStatus.SCANNING : RepoStatus.CONNECTED)
                .autoAnalyze(autoAnalyze)
                .defaultBranch(resolvedDefaultBranch)
                .connectedBy(callerId)
                .build();

        Repo saved = repoRepository.save(repo);

        projectRepoRepository.save(ProjectRepo.builder()
                .project(project)
                .repo(saved)
                .linkedBy(callerId)
                .linkedAt(Instant.now())
                .build());

        syncOpenPullRequests(saved);
        installGitHubWebhook(saved);

        // ⚠️ REVIEW LATER: webhook_installation, initial_dependency_scan, send_repo_connected_notification not yet implemented
        eventPublisher.publishEvent(new RepoConnectedEvent(saved.getId(), orgId, callerId, saved.getProvider()));

        return ConnectRepoResponse.builder()
                .repositoryId(saved.getId())
                .name(saved.getName())
                .provider(saved.getProvider().name())
                .webhookUrl(saved.getWebhookUrl())
                .webhookSecret(saved.getWebhookSecret())
                .status(saved.getStatus().name())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    public Boolean isValidRepoCredentials(ConnectRepoRequest req) {
        try {
            fetchGitHubRepo(extractFullName(req.getRepositoryUrl()), req.getAccessToken());
        } catch (InvalidRepoCredentialsException | RepoNotFoundException e) {
            return false;
        }
        return true;
    }
    @Transactional(readOnly = true)
    public List<RepoSummaryResponse> listRepos(UUID projectId, UUID callerId) {
        // ⚠️ REVIEW LATER: authorization checks not yet implemented
        findProject(projectId);
        return projectRepoRepository.findByProjectId(projectId)
                .stream()
                .map(link -> toSummaryResponse(link.getRepo()))
                .toList();
    }

    @Transactional(readOnly = true)
    public RepoDetailResponse getRepo(UUID repoId, UUID projectId, UUID callerId) {
        // ⚠️ REVIEW LATER: authorization checks not yet implemented
        findProject(projectId);
        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        return toDetail(repo);
    }

    @Transactional
    public RepoDetailResponse updateRepo(UUID repoId, UUID projectId, UUID callerId, UpdateRepoRequest req) {
        // ⚠️ REVIEW LATER: authorization checks not yet implemented
        Project project = findProject(projectId);
        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        UUID orgId = project.getOrganization().getId();

        if (Boolean.TRUE.equals(req.getReconnect())) {
            if (repo.getStatus() != RepoStatus.DISCONNECTED) {
                throw new RepoNotConnectedException(
                        "Repository is not in DISCONNECTED state and cannot be reconnected: " + repoId);
            }
            repo.setStatus(RepoStatus.CONNECTED);
            // ⚠️ REVIEW LATER: reinstall_webhook async side effect not yet implemented
            eventPublisher.publishEvent(new RepoReconnectedEvent(repoId, orgId, callerId));
        }

        applyRepoUpdates(repo, req);

        if (Boolean.TRUE.equals(req.getRefreshWebhook())) {
            repo.setWebhookSecret(UUID.randomUUID().toString());
            // ⚠️ REVIEW LATER: remove_old_webhook and install_new_webhook async side effects not yet implemented
            eventPublisher.publishEvent(new WebhookRefreshedEvent(repoId, orgId, callerId));
        }

        Repo saved = repoRepository.save(repo);

        if (!Boolean.TRUE.equals(req.getReconnect())) {
            // ⚠️ REVIEW LATER: pipeline and aiModel update logic is not implemented.
            eventPublisher.publishEvent(new RepoUpdatedEvent(saved.getId(), orgId, callerId));
        }

        return toDetail(saved);
    }

    @Transactional
    public void deleteRepo(UUID repoId, UUID projectId, UUID callerId, boolean deleteAnalysisHistory) {
        // ⚠️ REVIEW LATER: authorization checks not yet implemented
        Project project = findProject(projectId);
        Repo repo = findRepo(repoId);
        UUID orgId = project.getOrganization().getId();

        ProjectRepo link = projectRepoRepository.findByProjectIdAndRepoId(projectId, repoId)
                .orElseThrow(() -> new ProjectRepoLinkNotFoundException(
                        "Repository " + repoId + " is not linked to project " + projectId));
        projectRepoRepository.delete(link);

        if (deleteAnalysisHistory) {
            pullRequestRepository.deleteAll(pullRequestRepository.findByRepoId(repoId));
        }

        List<ProjectRepo> remainingLinks = projectRepoRepository.findByRepoId(repoId);
        if (remainingLinks.isEmpty() && repo.getStatus() != RepoStatus.DISCONNECTED) {
            repo.setStatus(RepoStatus.DISCONNECTED);
            repoRepository.save(repo);
            // ⚠️ REVIEW LATER: remove_webhook async side effect not yet implemented
            eventPublisher.publishEvent(new RepoDisconnectedEvent(repoId, orgId, callerId));
        }
    }

    // ── GitHub API ────────────────────────────────────────────────────────────

    private record GitHubRepoInfo(String name, String fullName, String defaultBranch, String htmlUrl) {}

    private GitHubRepoInfo fetchGitHubRepo(String fullName, String accessToken) {
        Map<String, Object> body = githubRestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/repos/" + fullName)
                        .build(false) )
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .onStatus(
                        status -> status.value() == 401 || status.value() == 403,
                        (request, response) -> {
                            throw new InvalidRepoCredentialsException(
                                    "GitHub access token is invalid or lacks access to repository: " + fullName);
                        })
                .onStatus(
                        status -> status.value() == 404,
                        (request, response) -> {
                            throw new RepoNotFoundException(
                                    "Repository not found on GitHub: " + fullName);
                        })
                .body(new ParameterizedTypeReference<>() {});

        return new GitHubRepoInfo(
                (String) body.get("name"),
                (String) body.get("full_name"),
                (String) body.get("default_branch"),
                (String) body.get("html_url"));
    }

    private void installGitHubWebhook(Repo repo) {
        log.info("[Webhook] Installing GitHub webhook for repo: {} → {}", repo.getFullName(), repo.getWebhookUrl());
        try {
            Map<String, Object> config = Map.of(
                    "url", repo.getWebhookUrl(),
                    "content_type", "json",
                    "secret", repo.getWebhookSecret(),
                    "insecure_ssl", "0"
            );
            Map<String, Object> body = Map.of(
                    "name", "web",
                    "active", true,
                    "events", List.of("pull_request"),
                    "config", config
            );
            log.debug("[Webhook] Sending POST /repos/{}/hooks with payload: {}", repo.getFullName(), body);
            githubRestClient.post()
                    .uri("/repos/" + repo.getFullName() + "/hooks")
                    .header("Authorization", "Bearer " + repo.getAccessToken())
                    .header("Content-Type", "application/json")
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("[Webhook] Successfully installed GitHub webhook for repo: {}", repo.getFullName());
        } catch (Exception e) {
            log.error("[Webhook] GitHub webhook installation failed for repo: {} — {}", repo.getFullName(), e.getMessage(), e);
        }
    }

    private record GitHubPRInfo(int number, String title, String author,
                               String sourceBranch, String targetBranch) {}

    @SuppressWarnings("unchecked")
    private void syncOpenPullRequests(Repo repo) {
        try {
            List<Map<String, Object>> prs = githubRestClient.get()
                    .uri("/repos/" + repo.getFullName() + "/pulls?state=open&per_page=100")
                    .header("Authorization", "Bearer " + repo.getAccessToken())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (prs == null) return;

            for (Map<String, Object> pr : prs) {
                int prNumber = (Integer) pr.get("number");
                if (pullRequestRepository.existsByRepoIdAndPrNumber(repo.getId(), prNumber)) continue;

                String title  = (String) pr.get("title");
                Map<String, Object> user = (Map<String, Object>) pr.get("user");
                String author = user != null ? (String) user.get("login") : "unknown";
                Map<String, Object> head = (Map<String, Object>) pr.get("head");
                Map<String, Object> base = (Map<String, Object>) pr.get("base");
                String sourceBranch = head != null ? (String) head.get("ref") : "";
                String targetBranch = base != null ? (String) base.get("ref") : "";

                pullRequestRepository.save(PullRequest.builder()
                        .repo(repo)
                        .prNumber(prNumber)
                        .title(title != null ? title : "")
                        .author(author)
                        .sourceBranch(sourceBranch != null ? sourceBranch : "")
                        .targetBranch(targetBranch != null ? targetBranch : "")
                        .status(io.autoint.enums.PRStatus.OPEN)
                        .analysisStatus(io.autoint.enums.AnalysisStatus.PENDING)
                        .build());
            }
        } catch (Exception e) {
            log.warn("Initial PR sync failed for repo {}: {}", repo.getFullName(), e.getMessage());
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private void assertRepoLinkedToProject(UUID repoId, UUID projectId) {
        if (!projectRepoRepository.existsByProjectIdAndRepoId(projectId, repoId)) {
            throw new ProjectRepoLinkNotFoundException(
                    "Repository " + repoId + " is not linked to project " + projectId);
        }
    }

    private Repo findRepo(UUID repoId) {
        return repoRepository.findById(repoId)
                .orElseThrow(() -> new RepoNotFoundException("Repository not found: " + repoId));
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private void applyRepoUpdates(Repo repo, UpdateRepoRequest req) {
        if (req.getDefaultBranch() != null) {
            repo.setDefaultBranch(req.getDefaultBranch().trim());
        }
        if (req.getAccessTokenRef() != null) {
            repo.setAccessToken(trimToNull(req.getAccessTokenRef()));
        }
        if (req.getAutoAnalyze() != null) {
            repo.setAutoAnalyze(req.getAutoAnalyze());
        }
        if (req.getSeverityThreshold() != null) {
            repo.setSeverityThreshold(req.getSeverityThreshold());
        }
        if (req.getRequiredApprovals() != null) {
            repo.setRequiredApprovals(req.getRequiredApprovals());
        }
        // ⚠️ REVIEW LATER: enableAutoMergeBlock is stored implicitly via severityThreshold; revisit if a dedicated flag is needed
    }

    // ── Auth helpers (not yet called — authorization will be wired up later) ──

    private void assertOrgMember(UUID orgId, UUID userId) {
        if (!organizationMemberRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    private void assertOrgOwnerOrAdminOrProjectAdmin(Project project, UUID userId) {
        if (!canManageProject(project, userId)) {
            throw new ForbiddenActionException("Only organization owner/admin or project admin can perform this action.");
        }
    }

    private boolean canManageProject(Project project, UUID userId) {
        boolean isOrgAdminOrOwner = organizationMemberRepository
                .findByOrganizationIdAndUserId(project.getOrganization().getId(), userId)
                .map(this::isOrgAdminOrOwner)
                .orElse(false);
        boolean isProjectAdmin = projectMemberRepository.findByProjectIdAndUserId(project.getId(), userId)
                .map(m -> m.getProjectRole() == ProjectRole.PROJECT_ADMIN)
                .orElse(false);
        return isOrgAdminOrOwner || isProjectAdmin;
    }

    private boolean isOrgAdminOrOwner(OrganizationMember member) {
        return member.getRole() == OrgRole.ORG_OWNER || member.getRole() == OrgRole.ORG_ADMIN;
    }

    // ── Mapping helpers ───────────────────────────────────────────────────────

    private RepoSummaryResponse toSummaryResponse(Repo repo) {
        long totalPRsAnalyzed = pullRequestRepository.countByRepoIdAndAnalysisStatusCompleted(repo.getId());
        long breakingChangesDetected = pullRequestRepository.findByRepoId(repo.getId())
                .stream()
                .mapToLong(pr -> breakingChangeRepository.countByPullRequestId(pr.getId()))
                .sum();
        return RepoSummaryResponse.builder()
                .id(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .fullName(repo.getFullName())
                .status(repo.getStatus().name())
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .totalPRsAnalyzed((int) totalPRsAnalyzed)
                .breakingChangesDetected((int) breakingChangesDetected)
                .createdAt(repo.getCreatedAt())
                .build();
    }

    private RepoDetailResponse toDetail(Repo repo) {
        RepoSettingsResponse settings = RepoSettingsResponse.builder()
                .enableAutoMergeBlock(repo.getSeverityThreshold() != null)
                .severityThreshold(repo.getSeverityThreshold() != null ? repo.getSeverityThreshold().name() : null)
                .requiredApprovals(repo.getRequiredApprovals())
                .build();
        return RepoDetailResponse.builder()
                .id(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .fullName(repo.getFullName())
                .repositoryUrl(repo.getRepositoryUrl())
                .defaultBranch(repo.getDefaultBranch())
                .webhookUrl(repo.getWebhookUrl())
                .webhookStatus(repo.getWebhookStatus().name())
                .autoAnalyze(repo.isAutoAnalyze())
                .dependencyCount(0)   // ⚠️ REVIEW LATER: dependency scanning not yet implemented
                .apiEndpointCount(0)  // ⚠️ REVIEW LATER: API endpoint scanning not yet implemented
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .projectCount(projectRepoRepository.findByRepoId(repo.getId()).size())
                .createdAt(repo.getCreatedAt())
                .updatedAt(repo.getUpdatedAt())
                .settings(settings)
                .build();
    }

    private String extractFullName(String repositoryUrl) {
        String url = repositoryUrl.trim().toLowerCase();
        if (url.endsWith(".git")) {
            url = url.substring(0, url.length() - 4);
        }
        String[] parts = url.split("/");
        if (parts.length >= 2) {
            return parts[parts.length - 2] + "/" + parts[parts.length - 1];
        }
        return url;
    }

    private String deriveRepoName(String fullName) {
        int slash = fullName.lastIndexOf('/');
        return slash >= 0 ? fullName.substring(slash + 1) : fullName;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
