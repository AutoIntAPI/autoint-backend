// personal access token repo service

package io.autoint.service.repo;

import java.net.URI;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import io.autoint.constant.RepoConstants;
import io.autoint.dto.repo.ConnectRepoRequest;
import io.autoint.dto.repo.ConnectRepoResponse;
import io.autoint.dto.repo.ValidateRepoResponse;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectRepoAttachment;
import io.autoint.entity.Repo;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.RepoInstalledEvent;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ConflictException;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.integration.GitHubApiClient;
import io.autoint.service.project.ProjectRepoAttachmentService;
import io.autoint.service.project.ProjectService;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class PATRepoService {

    private final AuthorizationService authorizationService;
    private final RepoRepository repoRepository;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final ProjectService projectService;
    private final RepoUrlDetailsService repoDetailsService;
    private final ProjectRepoAttachmentService projectRepoAttachmentService;
    private final GitHubApiClient gitHubApiClient;
    private final ApplicationEventPublisher eventPublisher;
    private final RepoConnectionValidationService repoConnectionValidationService;
    @Value("${autoint.webhook.base-url}")
    private String webhookBaseUrl;

    public ValidateRepoResponse validateRepoConnection(UUID projectId, UUID callerId, ConnectRepoRequest req) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        RepoProvider derivedProvider = inferProviderFromRepositoryUrl(req.getRepositoryUrl());

        if (derivedProvider == null) {
            throw new BadRequestException("Repository URL isn't supported.");
        }
        if (req.getProvider() != derivedProvider) {
            throw new BadRequestException("Provider does not match repository URL host.");
        }

        String normalizedFullName = repoDetailsService.extractFullName(req.getRepositoryUrl());
        GitHubApiClient.RepoInfo ghRepo = validateRepoCredentials(req, normalizedFullName, derivedProvider);
        boolean alreadyInstalledInApp = repoRepository.existsByProviderAndFullName(derivedProvider, normalizedFullName);
        boolean alreadyAttachedToProject = projectRepoAttachmentRepository.existsByProjectIdAndRepoFullName(
                projectId,
                normalizedFullName);
        boolean installable = !alreadyInstalledInApp && !alreadyAttachedToProject;
        String installabilityReason = null;
        if (alreadyAttachedToProject) {
            installabilityReason = "ALREADY_ATTACHED_TO_PROJECT";
        } else if (alreadyInstalledInApp) {
            installabilityReason = "ALREADY_INSTALLED_IN_APP";
        }

        String resolvedDefaultBranch = repoDetailsService.trimToNull(req.getDefaultBranch()) != null
                ? req.getDefaultBranch().trim()
                : repoDetailsService.trimToNull(ghRepo.defaultBranch()) != null ? ghRepo.defaultBranch().trim() : "main";

        String validationToken = repoConnectionValidationService.createToken(
                callerId,
                projectId,
                derivedProvider,
                normalizedFullName,
                ghRepo.htmlUrl(),
                ghRepo.name(),
                resolvedDefaultBranch,
                req.getAccessToken());

        return ValidateRepoResponse.builder()
                .valid(true)
                .installable(installable)
                .installabilityReason(installabilityReason)
                .validationToken(validationToken)
                .provider(derivedProvider)
                .name(ghRepo.name())
                .fullName(normalizedFullName)
                .repositoryUrl(ghRepo.htmlUrl())
                .defaultBranch(resolvedDefaultBranch)
                .build();
    }

    // install a brand-new repo into the application, then attach it to the project
    @Transactional
    public ConnectRepoResponse installRepo(UUID projectId, UUID callerId, ConnectRepoRequest req) {

        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        Project project = projectService.findProject(projectId);

        UUID orgId = project.getOrganization().getId();

        RepoProvider derivedProvider = inferProviderFromRepositoryUrl(req.getRepositoryUrl());

        if (derivedProvider == null) {
            throw new BadRequestException("Repository URL isn't supported.");
        }
        if (req.getProvider() != derivedProvider) {
            throw new BadRequestException("Provider does not match repository URL host.");
        }

        // TODO: gitlab support
        if (derivedProvider != RepoProvider.GITHUB) {
            throw new BadRequestException("Manual connection currently supports GitHub repositories only.");
        }
        String normalizedFullName = repoDetailsService.extractFullName(req.getRepositoryUrl());
        if (req.getValidationToken() == null || req.getValidationToken().isBlank()) {
            throw new BadRequestException("validationToken is required.");
        }
        RepoConnectionValidationService.ValidatedRepoClaims validatedRepo = repoConnectionValidationService.validateToken(
                req.getValidationToken().trim(),
                callerId,
                projectId,
                derivedProvider,
                normalizedFullName,
                req.getAccessToken());

        projectRepoAttachmentService.validateRepoNotAlreadyConnected(projectId, normalizedFullName);
        validateRepoNotAlreadyInstalled(validatedRepo.provider(), validatedRepo.fullName());

        String webhookSecret = (req.getWebhookSecret() != null && !req.getWebhookSecret().isBlank())
                ? req.getWebhookSecret()
                : UUID.randomUUID().toString();

        String webhookPath = req.getProvider() == RepoProvider.GITHUB
                ? RepoConstants.WEBHOOK_BASE_PATH_GITHUB
                : RepoConstants.WEBHOOK_BASE_PATH_GITLAB;

        boolean autoAnalyze = req.getAutoAnalyze() == null || req.getAutoAnalyze();

        Repo repo = createRepo(
                req,
                validatedRepo,
                callerId,
                webhookSecret,
                webhookPath,
                autoAnalyze);

        ProjectRepoAttachment attachment = projectRepoAttachmentService.attachRepoToProject(project, repo, callerId);

        eventPublisher.publishEvent(new RepoInstalledEvent(
                repo.getId(),
                project.getId(),
                attachment.getId(),
                orgId,
                callerId,
                repo.getProvider()));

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

    // validate the repository credentials
    private GitHubApiClient.RepoInfo validateRepoCredentials(
            ConnectRepoRequest req,
            String normalizedFullName,
            RepoProvider derivedProvider) {
        if (derivedProvider == null) {
            throw new BadRequestException("Repository URL isn't supported.");
        }

        if (derivedProvider != RepoProvider.GITHUB) {
            throw new BadRequestException("Manual connection currently supports GitHub repositories only.");
        }

        if (req.getAccessToken() == null || req.getAccessToken().isBlank()) {
            throw new BadRequestException("GitHub access token is required.");
        }

        try {
            return gitHubApiClient.fetchRepo(normalizedFullName, req.getAccessToken());
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Failed to validate repo credentials for {}", normalizedFullName, ex);
            throw new BadRequestException("Invalid repository URL or access token.");
        }
    }

    private Repo createRepo(
            ConnectRepoRequest req,
            RepoConnectionValidationService.ValidatedRepoClaims validatedRepo,
            UUID callerId,
            String webhookSecret,
            String webhookPath,
            boolean autoAnalyze) {
        String resolvedDefaultBranch = repoDetailsService.trimToNull(req.getDefaultBranch()) != null
                ? req.getDefaultBranch().trim()
                : validatedRepo.defaultBranch();

        String resolvedRepoName = repoDetailsService.trimToNull(validatedRepo.repoName()) != null
                ? validatedRepo.repoName().trim()
                : repoDetailsService.deriveRepoName(validatedRepo.fullName());

        return repoRepository.save(Repo.builder()
                .name(resolvedRepoName)
                .fullName(validatedRepo.fullName())
                .repositoryUrl(validatedRepo.repositoryUrl())
                .provider(validatedRepo.provider())
                .accessToken(req.getAccessToken())
                .webhookSecret(webhookSecret)
                .webhookUrl(webhookBaseUrl + webhookPath)
                .webhookStatus(WebhookStatus.PENDING)
                .status(autoAnalyze ? RepoStatus.SCANNING : RepoStatus.CONNECTED)
                .autoAnalyze(autoAnalyze)
                .defaultBranch(resolvedDefaultBranch)
                .connectedBy(callerId)
                .build());
    }

    private void validateRepoNotAlreadyInstalled(RepoProvider provider, String fullName) {
        if (repoRepository.findByProviderAndFullName(provider, fullName).isPresent()) {
            throw new ConflictException("Repository is already installed in the application: " + fullName);
        }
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
