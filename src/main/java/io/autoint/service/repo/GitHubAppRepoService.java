package io.autoint.service.repo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.AutointApplication;
import io.autoint.constant.RepoConstants;
import io.autoint.dto.integration.GitHubAppInstallResponse;
import io.autoint.dto.integration.GitHubAppRepoOutcome;
import io.autoint.dto.integration.GitHubAppRepoResultResponse;
import io.autoint.dto.repo.ConnectRepoResponse;
import io.autoint.entity.GitHubInstallation;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectRepoAttachment;
import io.autoint.entity.Repo;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.WebhookStatus;
import io.autoint.event.ProjectReposUpdatedEvent;
import io.autoint.event.RepoInstalledEvent;
import io.autoint.repository.repo.GitHubInstallationRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.integration.GitHubApiClient;
import io.autoint.service.integration.GitHubAppService;
import io.autoint.service.project.ProjectRepoAttachmentService;
import io.autoint.service.project.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class GitHubAppRepoService {

	private final AutointApplication autointApplication;
    private final AuthorizationService authorizationService;
	private final ProjectService projectService;
	private final RepoRepository repoRepository;
	private final GitHubInstallationRepository gitHubInstallationRepository;
	private final ProjectRepoAttachmentService projectRepoAttachmentService;
	private final GitHubApiClient gitHubApiClient;
	private final GitHubAppService gitHubAppService;
	private final ApplicationEventPublisher eventPublisher;

	@Value("${autoint.webhook.base-url}")
	private String webhookBaseUrl;

	@Value("${autoint.webhook.webhook-secret}")
	private String webhookSecret;

	@Transactional
	public GitHubAppInstallResponse installRepos(Long installationId, UUID projectId, UUID callerId) {
		authorizationService.requireRole(callerId, projectId, ProjectRole.OWNER, ProjectRole.ADMIN);

		Project project = projectService.findProject(projectId);
		GitHubApiClient.InstallationInfo info = fetchInstallationInfo(installationId);
		GitHubInstallation installation = saveInstallation(installationId, info, callerId);
		List<GitHubApiClient.RepoInfo> grantedRepos = fetchGrantedRepos(installationId);

		List<ConnectRepoResponse> connectedRepos = new ArrayList<>();
		List<GitHubAppRepoResultResponse> repoResults = new ArrayList<>();

		for (GitHubApiClient.RepoInfo grantedRepo : grantedRepos) {
			try {
				ProcessedRepo processed = processGrantedRepo(grantedRepo, project, installation,
						callerId);
				connectedRepos.add(toConnectResponse(processed.repo()));
				repoResults.add(toResult(processed));
			} catch (RuntimeException ex) {
				log.error("Failed to process GitHub App repository {} for project {}: {}",
						grantedRepo.fullName(), projectId, ex.getMessage(), ex);
				repoResults.add(GitHubAppRepoResultResponse.builder()
						.fullName(grantedRepo.fullName())
						.outcome(GitHubAppRepoOutcome.FAILED)
						.reason(ex.getMessage())
						.build());
			}
		}

		eventPublisher.publishEvent(new ProjectReposUpdatedEvent(projectId, callerId));

		return GitHubAppInstallResponse.builder()
				.installationId(installation.getId())
				.githubInstallationId(installationId)
				.accountLogin(installation.getAccountLogin())
				.accountType(installation.getAccountType())
				.installedAt(installation.getInstalledAt())
				.connectedRepos(connectedRepos)
				.repoResults(repoResults)
				.build();
	}

	private GitHubApiClient.InstallationInfo fetchInstallationInfo(Long installationId) {
		String appJwt = gitHubAppService.generateAppJwt();
		return gitHubApiClient.fetchInstallationInfo(installationId, appJwt);
	}

	private List<GitHubApiClient.RepoInfo> fetchGrantedRepos(Long installationId) {
		String installationToken = gitHubAppService.getInstallationToken(installationId);
		return gitHubApiClient.listInstallationRepos(installationToken);
	}

	private GitHubInstallation saveInstallation(
			Long installationId,
			GitHubApiClient.InstallationInfo info,
			UUID callerId) {
		GitHubInstallation installation = gitHubInstallationRepository.findByInstallationId(installationId)
				.orElseGet(() -> GitHubInstallation.builder()
						.installationId(installationId)
						.installedBy(callerId)
						.build());
		installation.setAccountLogin(info.accountLogin());
		installation.setAccountType(info.accountType());
		return gitHubInstallationRepository.save(installation);
	}

	private ProcessedRepo processGrantedRepo(
			GitHubApiClient.RepoInfo grantedRepo,
			Project project,
			GitHubInstallation installation,
			UUID callerId) {

		// check if repo already exists in our system based on provider and full name
		Repo repo = repoRepository.findByProviderAndFullName(RepoProvider.GITHUB, grantedRepo.fullName())
				.orElse(null);

		if (repo == null) {
			// create new repo and attach to project
			Repo created = createRepo(grantedRepo, installation, callerId);
			ProjectRepoAttachment attachment = projectRepoAttachmentService.attachRepoToProject(
					project, created, callerId);
			publishInstalledEvent(created, project, attachment, callerId);
			return new ProcessedRepo(created, attachment, GitHubAppRepoOutcome.INSTALLED);
		}

		boolean appAuthChanged = repo.getGithubInstallation() == null
				|| !Objects.equals(
						repo.getGithubInstallation().getInstallationId(),
						installation.getInstallationId());
		if (appAuthChanged) {
			repo.setGithubInstallation(installation);
			repo = repoRepository.save(repo);
		}

		boolean alreadyAttached = projectRepoAttachmentService.isRepoAttached(project.getId(), repo.getId());
		ProjectRepoAttachment attachment = projectRepoAttachmentService.attachRepoToProject(project, repo,
				callerId);

		// REVIEW: can dublicate webhooks
		// publishInstalledEvent(repo, project, attachment, callerId);

		GitHubAppRepoOutcome outcome = appAuthChanged
				? GitHubAppRepoOutcome.APP_AUTH_ADDED
				: alreadyAttached ? GitHubAppRepoOutcome.ALREADY_ATTACHED
						: GitHubAppRepoOutcome.ATTACHED;
		return new ProcessedRepo(repo, attachment, outcome);
	}

	private Repo createRepo(
			GitHubApiClient.RepoInfo grantedRepo,
			GitHubInstallation installation,
			UUID callerId) {
		String defaultBranch = grantedRepo.defaultBranch() == null || grantedRepo.defaultBranch().isBlank()
				? "main"
				: grantedRepo.defaultBranch().trim();

		return repoRepository.save(Repo.builder()
				.name(grantedRepo.name())
				.fullName(grantedRepo.fullName())
				.repositoryUrl(grantedRepo.htmlUrl())
				.provider(RepoProvider.GITHUB)
				.githubInstallation(installation)
				.webhookSecret(webhookSecret)
				.webhookUrl(webhookBaseUrl + RepoConstants.WEBHOOK_BASE_PATH_GITHUB)
				.webhookStatus(WebhookStatus.PENDING)
				.status(RepoStatus.CONNECTED)
				.defaultBranch(defaultBranch)
				.connectedBy(callerId)
				.build());
	}

	private void publishInstalledEvent(
			Repo repo,
			Project project,
			ProjectRepoAttachment attachment,
			UUID callerId) {
		eventPublisher.publishEvent(new RepoInstalledEvent(
				repo.getId(),
				project.getId(),
				attachment.getId(),
				project.getOrganization().getId(),
				callerId,
				repo.getProvider()));
	}

	private GitHubAppRepoResultResponse toResult(ProcessedRepo processed) {
		return GitHubAppRepoResultResponse.builder()
				.repoId(processed.repo().getId())
				.projectRepoId(processed.attachment().getId())
				.fullName(processed.repo().getFullName())
				.outcome(processed.outcome())
				.build();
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

	private record ProcessedRepo(
			Repo repo,
			ProjectRepoAttachment attachment,
			GitHubAppRepoOutcome outcome) {
	}
}
