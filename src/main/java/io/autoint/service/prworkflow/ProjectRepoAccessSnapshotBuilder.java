package io.autoint.service.prworkflow;

import io.autoint.enums.RepoStatus;
import io.autoint.exception.BadRequestException;
import io.autoint.model.dto.internal.ProjectRepoAccessSnapshot;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Repo;
import io.autoint.repository.RepoRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProjectRepoAccessSnapshotBuilder {

    private final RepoRepository repoRepository;
    private final GitHubRepoAccessTokenProvider repoAccessTokenProvider;

    @Transactional(readOnly = true)
    public List<ProjectRepoAccessSnapshot> buildForPullRequest(PullRequest pullRequest) {
        List<Repo> repos = repoRepository.findByProjectId(pullRequest.getRepo().getProject().getId())
                .stream()
                .filter(repo -> repo.getStatus() == RepoStatus.CONNECTED || repo.getStatus() == RepoStatus.SCANNING)
                .toList();

        List<String> inaccessibleRepos = new ArrayList<>();
        List<ProjectRepoAccessSnapshot> snapshots = new ArrayList<>();

        for (Repo repo : repos) {
            try {
                GitHubRepoAccessTokenProvider.RepoAccessToken token = repoAccessTokenProvider.resolveAccessToken(repo);
                snapshots.add(new ProjectRepoAccessSnapshot(
                        repo.getId(),
                        repo.getProvider().name(),
                        repo.getFullName(),
                        repo.getDefaultBranch(),
                        repo.getRepositoryUrl(),
                        token.accessToken(),
                        token.expiresAt()));
            } catch (RuntimeException ex) {
                inaccessibleRepos.add(repo.getFullName());
            }
        }

        if (!inaccessibleRepos.isEmpty()) {
            throw new BadRequestException("Cannot access repositories: " + String.join(", ", inaccessibleRepos));
        }

        return List.copyOf(snapshots);
    }
}
