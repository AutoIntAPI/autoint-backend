package io.autoint.service;

import io.autoint.constant.PRConstants;
import io.autoint.constant.RepoConstants;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.UserRoleName;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.RepoConnectedEvent;
import io.autoint.event.RepoDisconnectedEvent;
import io.autoint.event.RepoReconnectedEvent;
import io.autoint.event.WebhookRefreshedEvent;
import io.autoint.exception.ConnectedRepoNotFoundException;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InvalidRepoCredentialsException;
import io.autoint.exception.RepoAlreadyConnectedException;
import io.autoint.exception.RepoAlreadyDisconnectedException;
import io.autoint.exception.RepoNotConnectedException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.DisconnectRepoRequest;
import io.autoint.model.dto.request.ReconnectRepoRequest;
import io.autoint.model.dto.request.UpdateConnectedRepoRequest;
import io.autoint.model.dto.response.ConnectRepoResponse;
import io.autoint.model.dto.response.ConnectedRepoDetailResponse;
import io.autoint.model.dto.response.ConnectedRepoSettingsResponse;
import io.autoint.model.dto.response.ConnectedRepoSummaryResponse;
import io.autoint.model.dto.response.MessageResponse;
import io.autoint.model.dto.response.RepoConnectionTestResponse;
import io.autoint.model.dto.response.WebhookRefreshResponse;
import io.autoint.model.entity.ConnectedRepo;
import io.autoint.model.entity.User;
import io.autoint.repository.BreakingChangeRepository;
import io.autoint.repository.ConnectedRepoRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConnectedRepoService {

    private final ConnectedRepoRepository connectedRepoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final BreakingChangeRepository breakingChangeRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    // ⚠️ REVIEW LATER: BASE_URL for webhook URL construction — must be set to real public URL in production
    private final String webhookBaseUrl;

    public ConnectedRepoService(ConnectedRepoRepository connectedRepoRepository,
                                PullRequestRepository pullRequestRepository,
                                BreakingChangeRepository breakingChangeRepository,
                                UserRepository userRepository,
                                ApplicationEventPublisher eventPublisher,
                                @Value("${autoint.webhook.base-url:http://localhost:8080}") String webhookBaseUrl) {
        this.connectedRepoRepository = connectedRepoRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.breakingChangeRepository = breakingChangeRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.webhookBaseUrl = webhookBaseUrl;
    }

    @Transactional
    public ConnectRepoResponse connectRepo(UUID callerId, ConnectRepoRequest req) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        UUID orgId = caller.getOrganizationId();
        String normalizedFullName = extractFullName(req.getRepositoryUrl());

        if (connectedRepoRepository.existsByOrganizationIdAndFullName(orgId, normalizedFullName)) {
            throw new RepoAlreadyConnectedException(
                "A repository with this full name is already connected in this organization: " + normalizedFullName);
        }

        // ⚠️ REVIEW LATER: actual HTTP call to provider (GitHub/GitLab API) not yet implemented
        // Currently skipping credential validation — InvalidRepoCredentialsException would be thrown here
        // when provider rejects the accessToken.

        String webhookSecret = (req.getWebhookSecret() != null && !req.getWebhookSecret().isBlank())
            ? req.getWebhookSecret()
            : UUID.randomUUID().toString();

        String webhookPath = req.getProvider() == RepoProvider.GITHUB
            ? RepoConstants.WEBHOOK_BASE_PATH_GITHUB
            : RepoConstants.WEBHOOK_BASE_PATH_GITLAB;
        String webhookUrl = webhookBaseUrl + webhookPath;

        boolean autoAnalyze = req.getAutoAnalyze() == null ? true : req.getAutoAnalyze();

        ConnectedRepo repo = ConnectedRepo.builder()
            .organizationId(orgId)
            .name(deriveRepoName(normalizedFullName))
            .fullName(normalizedFullName)
            .repositoryUrl(req.getRepositoryUrl().trim())
            .provider(req.getProvider())
            // ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — stored as plain string for now
            .accessToken(req.getAccessToken())
            .webhookSecret(webhookSecret)
            .webhookUrl(webhookUrl)
            .webhookStatus(WebhookStatus.ACTIVE)
            .status(autoAnalyze ? RepoStatus.SCANNING : RepoStatus.CONNECTED)
            .autoAnalyze(autoAnalyze)
            .connectedBy(callerId)
            .build();

        ConnectedRepo saved = connectedRepoRepository.save(repo);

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

    @Transactional(readOnly = true)
    public List<ConnectedRepoSummaryResponse> listRepos(UUID callerId) {
        User caller = findUser(callerId);
        UUID orgId = caller.getOrganizationId();

        return connectedRepoRepository.findByOrganizationId(orgId)
            .stream()
            .filter(repo -> repo.getStatus() != RepoStatus.DISCONNECTED)
            .map(this::toSummaryResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public ConnectedRepoDetailResponse getRepo(UUID repoId, UUID callerId) {
        ConnectedRepo repo = findRepo(repoId);
        User caller = findUser(callerId);
        assertSameOrg(repo.getOrganizationId(), caller);
        return toDetailResponse(repo);
    }

    @Transactional
    public ConnectedRepoDetailResponse updateRepo(UUID repoId, UUID callerId, UpdateConnectedRepoRequest req) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        ConnectedRepo repo = findRepo(repoId);
        assertSameOrg(repo.getOrganizationId(), caller);

        if (req.getAutoAnalyze() != null) {
            repo.setAutoAnalyze(req.getAutoAnalyze());
        }
        if (req.getSeverityThreshold() != null) {
            repo.setSeverityThreshold(req.getSeverityThreshold());
        }
        if (req.getRequiredApprovals() != null) {
            repo.setRequiredApprovals(req.getRequiredApprovals());
        }
        // enableAutoMergeBlock is mapped to severityThreshold being set — no separate field needed at entity level
        // ⚠️ REVIEW LATER: enableAutoMergeBlock behaviour is stored implicitly via severityThreshold; revisit if a dedicated flag is needed

        ConnectedRepo saved = connectedRepoRepository.save(repo);
        return toDetailResponse(saved);
    }

    @Transactional
    public MessageResponse disconnectRepo(UUID repoId, UUID callerId, DisconnectRepoRequest req) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        ConnectedRepo repo = findRepo(repoId);
        assertSameOrg(repo.getOrganizationId(), caller);

        if (repo.getStatus() == RepoStatus.DISCONNECTED) {
            throw new RepoAlreadyDisconnectedException("Repository is already disconnected: " + repoId);
        }

        repo.setStatus(RepoStatus.DISCONNECTED);

        boolean deleteHistory = req != null && Boolean.TRUE.equals(req.getDeleteAnalysisHistory());
        if (deleteHistory) {
            List<io.autoint.model.entity.PullRequest> prs = pullRequestRepository.findByConnectedRepoId(repoId);
            pullRequestRepository.deleteAll(prs);
        }

        connectedRepoRepository.save(repo);

        // ⚠️ REVIEW LATER: remove_webhook and archive_analysis_history async side effects not yet implemented
        eventPublisher.publishEvent(new RepoDisconnectedEvent(repoId, repo.getOrganizationId(), callerId));

        return MessageResponse.builder().message("Repository disconnected successfully.").build();
    }

    @Transactional
    public ConnectedRepoDetailResponse reconnectRepo(UUID repoId, UUID callerId, ReconnectRepoRequest req) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        ConnectedRepo repo = findRepo(repoId);
        assertSameOrg(repo.getOrganizationId(), caller);

        if (repo.getStatus() != RepoStatus.DISCONNECTED) {
            throw new RepoNotConnectedException(
                "Repository is not in DISCONNECTED state and cannot be reconnected: " + repoId);
        }

        if (req != null && req.getAccessToken() != null && !req.getAccessToken().isBlank()) {
            // ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — stored as plain string for now
            repo.setAccessToken(req.getAccessToken());
        }
        repo.setStatus(RepoStatus.CONNECTED);

        ConnectedRepo saved = connectedRepoRepository.save(repo);

        // ⚠️ REVIEW LATER: reinstall_webhook async side effect not yet implemented
        eventPublisher.publishEvent(new RepoReconnectedEvent(repoId, repo.getOrganizationId(), callerId));

        return toDetailResponse(saved);
    }

    @Transactional
    public WebhookRefreshResponse refreshWebhook(UUID repoId, UUID callerId) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        ConnectedRepo repo = findRepo(repoId);
        assertSameOrg(repo.getOrganizationId(), caller);

        String newSecret = UUID.randomUUID().toString();
        repo.setWebhookSecret(newSecret);
        connectedRepoRepository.save(repo);

        // ⚠️ REVIEW LATER: remove_old_webhook and install_new_webhook async side effects not yet implemented
        eventPublisher.publishEvent(new WebhookRefreshedEvent(repoId, repo.getOrganizationId(), callerId));

        return WebhookRefreshResponse.builder()
            .webhookUrl(repo.getWebhookUrl())
            .webhookSecret(newSecret)
            .build();
    }

    @Transactional(readOnly = true)
    public RepoConnectionTestResponse testConnection(UUID repoId, UUID callerId) {
        User caller = findUser(callerId);
        assertIsAdmin(caller);

        ConnectedRepo repo = findRepo(repoId);
        assertSameOrg(repo.getOrganizationId(), caller);

        // ⚠️ REVIEW LATER: actual HTTP call to provider (GitHub/GitLab API) not yet implemented — returning placeholder response
        return RepoConnectionTestResponse.builder()
            .credentialsValid(false)
            .webhookReachable(false)
            .lastWebhookDelivery(null)
            .permissions(List.of())
            .build();
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private ConnectedRepo findRepo(UUID repoId) {
        return connectedRepoRepository.findById(repoId)
            .orElseThrow(() -> new ConnectedRepoNotFoundException("Connected repository not found: " + repoId));
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }

    private void assertIsAdmin(User user) {
        if (user.getRoles() == null || !user.getRoles().contains(UserRoleName.ADMIN)) {
            throw new ForbiddenActionException("Only admins can perform this action.");
        }
    }

    private void assertSameOrg(UUID repoOrgId, User caller) {
        if (!repoOrgId.equals(caller.getOrganizationId())) {
            throw new ForbiddenActionException("You are not allowed to access this repository.");
        }
    }

    private String extractFullName(String repositoryUrl) {
        // Normalise to lowercase; extract "owner/repo" from URL
        String url = repositoryUrl.trim().toLowerCase();
        // Remove trailing .git if present
        if (url.endsWith(".git")) {
            url = url.substring(0, url.length() - 4);
        }
        // Extract last two path segments as fullName (owner/repo)
        String[] parts = url.split("/");
        if (parts.length >= 2) {
            return parts[parts.length - 2] + "/" + parts[parts.length - 1];
        }
        return url;
    }

    private String deriveRepoName(String fullName) {
        // fullName is "owner/repo" — return the repo part
        int slash = fullName.lastIndexOf('/');
        return slash >= 0 ? fullName.substring(slash + 1) : fullName;
    }

    private ConnectedRepoSummaryResponse toSummaryResponse(ConnectedRepo repo) {
        long totalPRsAnalyzed = pullRequestRepository.countByConnectedRepoIdAndAnalysisStatusCompleted(repo.getId());
        long breakingChangesDetected = pullRequestRepository.findByConnectedRepoId(repo.getId())
            .stream()
            .mapToLong(pr -> breakingChangeRepository.countByPullRequestId(pr.getId()))
            .sum();

        return ConnectedRepoSummaryResponse.builder()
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

    private ConnectedRepoDetailResponse toDetailResponse(ConnectedRepo repo) {
        ConnectedRepoSettingsResponse settings = ConnectedRepoSettingsResponse.builder()
            .enableAutoMergeBlock(repo.getSeverityThreshold() != null)
            .severityThreshold(repo.getSeverityThreshold() != null ? repo.getSeverityThreshold().name() : null)
            .requiredApprovals(repo.getRequiredApprovals())
            .build();

        return ConnectedRepoDetailResponse.builder()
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
            .createdAt(repo.getCreatedAt())
            .settings(settings)
            .build();
    }
}
