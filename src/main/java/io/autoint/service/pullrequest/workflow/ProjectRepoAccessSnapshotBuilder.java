package io.autoint.service.pullrequest.workflow;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.dto.internal.ProjectRepoAccessSnapshot;
import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.RepoStatus;
import io.autoint.exception.BadRequestException;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProjectRepoAccessSnapshotBuilder {

    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final GitHubRepoAccessTokenProvider repoAccessTokenProvider;

    @Transactional(readOnly = true)
    public List<ProjectRepoAccessSnapshot> buildForPullRequest(PullRequest pullRequest) {
        List<java.util.UUID> projectIds = projectRepoAttachmentRepository
                .findProjectIdsByRepoId(pullRequest.getRepo().getId());
        if (projectIds.isEmpty()) {
            throw new BadRequestException("Pull request repository is not attached to any project.");
        }

        List<Repo> repos = projectRepoAttachmentRepository.findReposByProjectId(projectIds.get(0))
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
