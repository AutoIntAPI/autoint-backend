package io.autoint.service.repo;

import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.entity.Repo;
import io.autoint.enums.AvailableRepoSource;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RepoAvailabilityPolicy {

    private final ProjectRepoAttachmentRepository attachmentRepository;

    public boolean isRepoAvailableForProject(Repo repo, UUID targetProjectId, UUID callerId) {
        return !attachmentRepository.existsByProject_IdAndRepo_Id(targetProjectId, repo.getId())
                && resolveAvailabilitySource(repo, callerId) != null;
    }

    public AvailableRepoSource resolveAvailabilitySource(Repo repo, UUID callerId) {
        boolean publicProject = attachmentRepository.existsPublicProjectForRepo(repo.getId());
        boolean ownedByCaller = callerId.equals(repo.getConnectedBy());

        if (publicProject && ownedByCaller) {
            return AvailableRepoSource.PUBLIC_PROJECT_AND_OWNED_BY_ME;
        }
        if (publicProject) {
            return AvailableRepoSource.PUBLIC_PROJECT;
        }
        if (ownedByCaller) {
            return AvailableRepoSource.OWNED_BY_ME;
        }
        return null;
    }
}
