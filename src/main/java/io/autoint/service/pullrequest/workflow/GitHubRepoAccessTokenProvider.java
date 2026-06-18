package io.autoint.service.pullrequest.workflow;

import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;

import io.autoint.entity.Repo;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.service.integration.GitHubApiClient;
import io.autoint.service.integration.GitHubAppService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GitHubRepoAccessTokenProvider {

    private static final Duration MINIMUM_TOKEN_VALIDITY = Duration.ofMinutes(10);

    private final GitHubAppService gitHubAppService;
    private final GitHubApiClient gitHubApiClient;

    public RepoAccessToken resolveAccessToken(Repo repo) {
        if (repo.getGithubInstallation() != null) {
            return resolveAndValidateInstallationToken(repo);
        }
        RepoAccessToken token = resolveStoredAccessToken(repo);
        gitHubApiClient.fetchRepo(repo.getFullName(), token.accessToken());
        return token;
    }

    private RepoAccessToken resolveAndValidateInstallationToken(Repo repo) {
        Long installationId = repo.getGithubInstallation().getInstallationId();
        GitHubAppService.DelegatedGitHubToken token = gitHubAppService.getDelegatedInstallationToken(
                installationId, MINIMUM_TOKEN_VALIDITY);
        try {
            gitHubApiClient.fetchRepo(repo.getFullName(), token.accessToken());
            return new RepoAccessToken(token.accessToken(), token.expiresAt());
        } catch (UnauthorizedException ex) {
            GitHubAppService.DelegatedGitHubToken refreshed = gitHubAppService.refreshDelegatedInstallationToken(
                    installationId);
            gitHubApiClient.fetchRepo(repo.getFullName(), refreshed.accessToken());
            return new RepoAccessToken(refreshed.accessToken(), refreshed.expiresAt());
        }
    }

    private RepoAccessToken resolveStoredAccessToken(Repo repo) {
        if (repo.getAccessToken() == null || repo.getAccessToken().isBlank()) {
            throw new BadRequestException("Repository has no stored access token: " + repo.getFullName());
        }
        return new RepoAccessToken(repo.getAccessToken(), null);
    }

    public record RepoAccessToken(String accessToken, Instant expiresAt) {
    }
}
