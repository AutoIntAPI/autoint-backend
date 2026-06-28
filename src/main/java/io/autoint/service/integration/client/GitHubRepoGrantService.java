package io.autoint.service.integration.client;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import io.autoint.entity.Repo;
import io.autoint.enums.RepoProvider;
import io.autoint.service.pullrequest.workflow.GitHubRepoTokenResolver;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GitHubRepoGrantService {

    private final GitHubApiClient gitHubApiClient;
    private final GitHubRepoTokenResolver tokenResolver;

    public boolean isGrantedByGitHubApp(Repo repo) {
        if (repo.getProvider() != RepoProvider.GITHUB || repo.getGithubInstallation() == null) {
            return false;
        }
        String token = tokenResolver.resolveAccessToken(repo);
        Set<String> grantedFullNames = listGrantedFullNames(token);
        return grantedFullNames.contains(normalize(repo.getFullName()));
    }

    public Set<String> listGrantedFullNames(String installationToken) {
        List<GitHubApiClient.RepoInfo> repos = gitHubApiClient.listInstallationRepos(installationToken);
        return repos.stream()
                .map(GitHubApiClient.RepoInfo::fullName)
                .map(this::normalize)
                .collect(Collectors.toSet());
    }

    private String normalize(String fullName) {
        return fullName == null ? "" : fullName.trim().toLowerCase(Locale.ROOT);
    }
}
