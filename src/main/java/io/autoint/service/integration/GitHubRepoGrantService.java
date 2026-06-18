package io.autoint.service.integration;

import io.autoint.enums.RepoProvider;
import io.autoint.entity.Repo;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class GitHubRepoGrantService {

    private final GitHubApiClient gitHubApiClient;

    public GitHubRepoGrantService(GitHubApiClient gitHubApiClient) {
        this.gitHubApiClient = gitHubApiClient;
    }

    public boolean isGrantedByGitHubApp(Repo repo) {
        if (repo.getProvider() != RepoProvider.GITHUB || repo.getGithubInstallation() == null) {
            return false;
        }
        String token = gitHubApiClient.resolveToken(repo);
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
