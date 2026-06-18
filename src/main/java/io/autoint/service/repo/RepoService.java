package io.autoint.service.repo;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.constant.RepoConstants;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.RepoConnectedEvent;
import io.autoint.event.RepoReconnectedEvent;
import io.autoint.event.RepoUpdatedEvent;
import io.autoint.event.WebhookRefreshedEvent;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ConflictException;
import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.dto.repo.ConnectRepoRequest;
import io.autoint.dto.repo.UpdateRepoRequest;
import io.autoint.dto.repo.ConnectRepoResponse;
import io.autoint.dto.integration.GitHubAppInstallResponse;
import io.autoint.dto.repo.RepoDetailResponse;
import io.autoint.dto.repo.RepoSettingsResponse;
import io.autoint.dto.repo.RepoSummaryResponse;
import io.autoint.entity.GitHubInstallation;
import io.autoint.entity.Project;
import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.repository.pullrequest.BreakingChangeRepository;
import io.autoint.repository.repo.GitHubInstallationRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.integration.GitHubApiClient;
import io.autoint.service.integration.GitHubAppService;
import io.autoint.service.project.ProjectRepoAttachmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class RepoService {

    private final AuthorizationService authorizationService;
    private final RepoRepository repoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final BreakingChangeRepository breakingChangeRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final GitHubInstallationRepository gitHubInstallationRepository;
    private final ProjectRepoAttachmentService projectRepoAttachmentService;
    private final RepoAttachabilityPolicy repoAttachabilityPolicy;
    private final ApplicationEventPublisher eventPublisher;
    private final GitHubApiClient gitHubApiClient;
    private final GitHubAppService gitHubAppService;
    @Value("${autoint.webhook.base-url:http://localhost:8080}")
    private String webhookBaseUrl;

    // ── Public methods ────────────────────────────────────────────────────────

    @Transactional
    public ConnectRepoResponse connectRepo(UUID projectId, UUID callerId, ConnectRepoRequest req) {

        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        Project project = findProject(projectId);
        UUID orgId = project.getOrganization().getId();
        RepoProvider derivedProvider = inferProviderFromRepositoryUrl(req.getRepositoryUrl());
        if (derivedProvider == null) {
            throw new BadRequestException("Repository URL host must be github.com or gitlab.com.");
        }
        if (req.getProvider() != derivedProvider) {
            throw new BadRequestException("Provider does not match repository URL host.");
        }
        if (derivedProvider != RepoProvider.GITHUB) {
            throw new BadRequestException("Manual connection currently supports GitHub repositories only.");
        }
        String normalizedFullName = extractFullName(req.getRepositoryUrl());

        if (projectRepoAttachmentRepository.existsByProjectIdAndRepoFullName(projectId, normalizedFullName)) {
            throw new ConflictException(
                    "A repository with this full name is already connected in this project: " + normalizedFullName);
        }

        // Validate the repository exists on GitHub and the token has access.
        // The returned data takes precedence over request values where GitHub is the
        // source of truth.
        // ⚠️ REVIEW LATER: transaction is held open during this HTTP call — consider
        // moving validation
        // to a pre-flight step outside @Transactional for better connection-pool
        // hygiene.
        GitHubApiClient.RepoInfo ghRepo = gitHubApiClient.fetchRepo(normalizedFullName, req.getAccessToken());

        String webhookSecret = (req.getWebhookSecret() != null && !req.getWebhookSecret().isBlank())
                ? req.getWebhookSecret()
                : UUID.randomUUID().toString();

        String webhookPath = req.getProvider() == RepoProvider.GITHUB
                ? RepoConstants.WEBHOOK_BASE_PATH_GITHUB
                : RepoConstants.WEBHOOK_BASE_PATH_GITLAB;

        boolean autoAnalyze = req.getAutoAnalyze() == null || req.getAutoAnalyze();

        // Use GitHub as the source of truth for repositoryUrl and defaultBranch.
        // The caller's defaultBranch overrides GitHub's value only when explicitly
        // provided.
        String resolvedDefaultBranch = (req.getDefaultBranch() != null && !req.getDefaultBranch().isBlank())
                ? req.getDefaultBranch().trim()
                : ghRepo.defaultBranch();

        Repo saved = repoRepository.findByProviderAndFullName(req.getProvider(), normalizedFullName)
                .map(existing -> {
                    existing.setName(ghRepo.name());
                    existing.setRepositoryUrl(ghRepo.htmlUrl());
                    existing.setAccessToken(req.getAccessToken());
                    existing.setDefaultBranch(resolvedDefaultBranch);
                    existing.setAutoAnalyze(autoAnalyze);
                    if (existing.getWebhookSecret() == null || existing.getWebhookSecret().isBlank()) {
                        existing.setWebhookSecret(webhookSecret);
                    }
                    if (existing.getWebhookUrl() == null || existing.getWebhookUrl().isBlank()) {
                        existing.setWebhookUrl(webhookBaseUrl + webhookPath);
                    }
                    existing.setWebhookStatus(WebhookStatus.ACTIVE);
                    existing.setStatus(autoAnalyze ? RepoStatus.SCANNING : RepoStatus.CONNECTED);
                    return repoRepository.save(existing);
                })
                .orElseGet(() -> repoRepository.save(Repo.builder()
                        .name(ghRepo.name())
                        .fullName(normalizedFullName)
                        .repositoryUrl(ghRepo.htmlUrl())
                        .provider(req.getProvider())
                        // ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — stored
                        // as plain string for now
                        .accessToken(req.getAccessToken())
                        .webhookSecret(webhookSecret)
                        .webhookUrl(webhookBaseUrl + webhookPath)
                        .webhookStatus(WebhookStatus.ACTIVE)
                        .status(autoAnalyze ? RepoStatus.SCANNING : RepoStatus.CONNECTED)
                        .autoAnalyze(autoAnalyze)
                        .defaultBranch(resolvedDefaultBranch)
                        .connectedBy(callerId)
                        .build()));

        projectRepoAttachmentService.attachCanonicalRepo(project, saved, callerId);

        syncOpenPullRequests(saved);
        installGitHubWebhook(saved);

        // ⚠️ REVIEW LATER: webhook_installation, initial_dependency_scan,
        // send_repo_connected_notification not yet implemented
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
        RepoProvider derivedProvider = inferProviderFromRepositoryUrl(req.getRepositoryUrl());
        if (derivedProvider == null || derivedProvider != req.getProvider() || derivedProvider != RepoProvider.GITHUB) {
            return false;
        }
        try {
            gitHubApiClient.fetchRepo(extractFullName(req.getRepositoryUrl()), req.getAccessToken());
        } catch (UnauthorizedException | NotFoundException e) {
            return false;
        }
        return true;
    }

    @Transactional(readOnly = true)
    public List<RepoSummaryResponse> listRepos(UUID projectId, UUID callerId) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN,
                ProjectRole.CONTRIBUTOR,
                ProjectRole.VIEWER);

        findProject(projectId);
        return projectRepoAttachmentRepository.findReposByProjectId(projectId)
                .stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RepoDetailResponse getRepo(UUID repoId, UUID projectId, UUID callerId) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN,
                ProjectRole.CONTRIBUTOR,
                ProjectRole.VIEWER);

        findProject(projectId);
        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        return toDetail(repo);
    }

    @Transactional
    public RepoDetailResponse updateRepo(UUID repoId, UUID projectId, UUID callerId, UpdateRepoRequest req) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        Project project = findProject(projectId);
        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        UUID orgId = project.getOrganization().getId();

        if (Boolean.TRUE.equals(req.getReconnect())) {
            if (repo.getStatus() != RepoStatus.DISCONNECTED) {
                throw new BadRequestException(
                        "Repository is not in DISCONNECTED state and cannot be reconnected: " + repoId);
            }
            repo.setStatus(RepoStatus.CONNECTED);
            // ⚠️ REVIEW LATER: reinstall_webhook async side effect not yet implemented
            eventPublisher.publishEvent(new RepoReconnectedEvent(repoId, orgId, callerId));
        }

        applyRepoUpdates(repo, req);

        if (Boolean.TRUE.equals(req.getRefreshWebhook())) {
            repo.setWebhookSecret(UUID.randomUUID().toString());
            // ⚠️ REVIEW LATER: remove_old_webhook and install_new_webhook async side
            // effects not yet implemented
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
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        projectRepoAttachmentService.detachRepo(projectId, repo.getId());
    }

    // ── GitHub App installation (bulk connect) ────────────────────────────────

    @Transactional
    public GitHubAppInstallResponse connectViaGitHubApp(Long installationId, UUID projectId, UUID callerId) {
        authorizationService.requireRole(callerId, projectId, ProjectRole.OWNER, ProjectRole.ADMIN);

        Project project = findProject(projectId);
        UUID orgId = project.getOrganization().getId();

        // Fetch installation account info and save/upsert the installation record
        String appJwt = gitHubAppService.generateAppJwt();
        GitHubApiClient.InstallationInfo info = gitHubApiClient.fetchInstallationInfo(installationId, appJwt);

        GitHubInstallation installation = gitHubInstallationRepository
                .findByInstallationId(installationId)
                .orElseGet(() -> gitHubInstallationRepository.save(
                        GitHubInstallation.builder()
                                .installationId(installationId)
                                .accountLogin(info.accountLogin())
                                .accountType(info.accountType())
                                .installedBy(callerId)
                                .build()));

        // List all repos granted in this installation
        String installationToken = gitHubAppService.getInstallationToken(installationId);
        List<GitHubApiClient.RepoInfo> grantedRepos = gitHubApiClient.listInstallationRepos(installationToken);

        List<ConnectRepoResponse> connected = grantedRepos.stream()
                .map(ghRepo -> connectSingleRepoViaApp(ghRepo, project, installation, callerId, orgId))
                .filter(java.util.Objects::nonNull)
                .toList();

        return GitHubAppInstallResponse.builder()
                .installationId(installation.getId())
                .githubInstallationId(installationId)
                .accountLogin(info.accountLogin())
                .accountType(info.accountType())
                .installedAt(installation.getInstalledAt())
                .connectedRepos(connected)
                .build();
    }

    private ConnectRepoResponse connectSingleRepoViaApp(
            GitHubApiClient.RepoInfo ghRepo,
            Project project,
            GitHubInstallation installation,
            UUID callerId,
            UUID orgId) {

        // Skip if already connected to this project
        if (projectRepoAttachmentRepository.existsByProjectIdAndRepoFullName(project.getId(), ghRepo.fullName())) {
            Repo existing = projectRepoAttachmentRepository.findRepoByProjectIdAndFullName(project.getId(), ghRepo.fullName())
                    .orElseThrow();
            existing.setGithubInstallation(installation);
            Repo saved = repoRepository.save(existing);
            syncOpenPullRequests(saved);
            installGitHubWebhook(saved);
            return toConnectResponse(saved);
        }

        String webhookSecret = UUID.randomUUID().toString();

        Repo saved = repoRepository.findByProviderAndFullName(RepoProvider.GITHUB, ghRepo.fullName())
                .map(existing -> {
                    existing.setName(ghRepo.name());
                    existing.setRepositoryUrl(ghRepo.htmlUrl());
                    existing.setGithubInstallation(installation);
                    existing.setDefaultBranch(ghRepo.defaultBranch() != null ? ghRepo.defaultBranch() : "main");
                    existing.setWebhookStatus(WebhookStatus.ACTIVE);
                    existing.setStatus(RepoStatus.CONNECTED);
                    return repoRepository.save(existing);
                })
                .orElseGet(() -> repoRepository.save(Repo.builder()
                        .name(ghRepo.name())
                        .fullName(ghRepo.fullName())
                        .repositoryUrl(ghRepo.htmlUrl())
                        .provider(RepoProvider.GITHUB)
                        .githubInstallation(installation)
                        .webhookSecret(webhookSecret)
                        .webhookUrl(webhookBaseUrl + RepoConstants.WEBHOOK_BASE_PATH_GITHUB)
                        .webhookStatus(WebhookStatus.ACTIVE)
                        .status(RepoStatus.CONNECTED)
                        .defaultBranch(ghRepo.defaultBranch() != null ? ghRepo.defaultBranch() : "main")
                        .connectedBy(callerId)
                        .build()));

        if (!repoAttachabilityPolicy.isAttachableToProject(saved, project.getId(), callerId)) {
            return null;
        }

        projectRepoAttachmentService.attachCanonicalRepo(project, saved, callerId);

        syncOpenPullRequests(saved);
        installGitHubWebhook(saved);

        eventPublisher.publishEvent(new RepoConnectedEvent(saved.getId(), orgId, callerId, saved.getProvider()));

        return toConnectResponse(saved);
    }

    private ConnectRepoResponse toConnectResponse(Repo repo) {
        return ConnectRepoResponse.builder()
                .repositoryId(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .webhookUrl(repo.getWebhookUrl())
                .webhookSecret(repo.getWebhookSecret())
                .status(repo.getStatus().name())
                .createdAt(repo.getCreatedAt())
                .build();
    }

    // ── GitHub API (delegated to GitHubApiClient) ─────────────────────────────

    private void installGitHubWebhook(Repo repo) {
        log.info("[Webhook] Installing GitHub webhook for repo: {} → {}", repo.getFullName(), repo.getWebhookUrl());
        try {
            gitHubApiClient.installWebhook(
                    repo.getFullName(), gitHubApiClient.resolveToken(repo),
                    repo.getWebhookUrl(), repo.getWebhookSecret());
            log.info("[Webhook] Successfully installed GitHub webhook for repo: {}", repo.getFullName());
        } catch (Exception e) {
            log.error("[Webhook] GitHub webhook installation failed for repo: {} — {}", repo.getFullName(),
                    e.getMessage(), e);
        }
    }

    
    private void syncOpenPullRequests(Repo repo) {
        try {
            List<Map<String, Object>> prs = gitHubApiClient.listOpenPullRequests(
                    repo.getFullName(), gitHubApiClient.resolveToken(repo));

            for (Map<String, Object> pr : prs) {
                int prNumber = (Integer) pr.get("number");
                if (pullRequestRepository.existsByRepoIdAndPrNumber(repo.getId(), prNumber))
                    continue;

                String title = (String) pr.get("title");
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
        if (!projectRepoAttachmentRepository.existsByProject_IdAndRepo_Id(projectId, repoId)) {
            throw new NotFoundException(
                    "Repository " + repoId + " is not linked to project " + projectId);
        }
    }

    private Repo findRepo(UUID repoId) {
        return repoRepository.findById(repoId)
                .orElseThrow(() -> new NotFoundException("Repository not found: " + repoId));
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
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
        // ⚠️ REVIEW LATER: enableAutoMergeBlock is stored implicitly via
        // severityThreshold; revisit if a dedicated flag is needed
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
                .dependencyCount(0) // ⚠️ TODO LATER: dependency scanning not yet implemented
                .apiEndpointCount(0) // ⚠️ TODO LATER: API endpoint scanning not yet implemented
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .projectCount((int) projectRepoAttachmentRepository.countByRepoId(repo.getId()))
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
        if (value == null)
            return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private RepoProvider inferProviderFromRepositoryUrl(String repositoryUrl) {
        if (repositoryUrl == null || repositoryUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(repositoryUrl.trim());
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            host = host.toLowerCase(Locale.ROOT);
            if (host.equals("github.com") || host.endsWith(".github.com")) {
                return RepoProvider.GITHUB;
            }
            if (host.equals("gitlab.com") || host.endsWith(".gitlab.com")) {
                return RepoProvider.GITLAB;
            }
            return null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
