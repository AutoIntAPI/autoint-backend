package io.autoint.service.pullrequest.workflow;

import java.time.Duration;

import org.springframework.stereotype.Service;

import io.autoint.entity.Repo;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.service.integration.client.GitHubApiClient;
import io.autoint.service.integration.client.GitHubAppService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GitHubRepoTokenResolver {

    private static final Duration MINIMUM_TOKEN_VALIDITY = Duration.ofMinutes(10);

    private final GitHubApiClient gitHubApiClient;
    private final GitHubAppService gitHubAppService;

    public String resolveAccessToken(Repo repo) {
        Long installationId = repo.getGithubInstallation() != null
                ? repo.getGithubInstallation().getInstallationId()
                : null;
        if (installationId == null) {
            String accessToken = repo.getAccessToken();
            if (accessToken == null || accessToken.isBlank()) {
                throw new BadRequestException("Repository has no stored access token: " + repo.getFullName());
            }
            gitHubApiClient.fetchRepo(repo.getFullName(), accessToken);
            return accessToken;
        }

        GitHubAppService.DelegatedGitHubToken token = gitHubAppService.getDelegatedInstallationToken(
                installationId, MINIMUM_TOKEN_VALIDITY);

        try {
            gitHubApiClient.fetchRepo(repo.getFullName(), token.accessToken());
            return token.accessToken();
        } catch (UnauthorizedException ex) {
            GitHubAppService.DelegatedGitHubToken refreshed = gitHubAppService.refreshDelegatedInstallationToken(
                    installationId);
            return refreshed.accessToken();
        }
    }
}
