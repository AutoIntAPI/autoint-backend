package io.autoint.service.repo;

import io.autoint.enums.AttachableRepoSource;
import io.autoint.entity.Repo;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class RepoAttachabilityPolicy {

    private final ProjectRepoAttachmentRepository attachmentRepository;

    public RepoAttachabilityPolicy(ProjectRepoAttachmentRepository attachmentRepository) {
        this.attachmentRepository = attachmentRepository;
    }

    public boolean isAttachableToProject(Repo repo, UUID targetProjectId, UUID callerId) {
        return !attachmentRepository.existsByProject_IdAndRepo_Id(targetProjectId, repo.getId())
                && resolveSource(repo, callerId) != null;
    }

    public AttachableRepoSource resolveSource(Repo repo, UUID callerId) {
        boolean publicProject = attachmentRepository.existsPublicProjectForRepo(repo.getId());
        boolean ownedByCaller = callerId.equals(repo.getConnectedBy());

        if (publicProject && ownedByCaller) {
            return AttachableRepoSource.PUBLIC_PROJECT_AND_OWNED_BY_ME;
        }
        if (publicProject) {
            return AttachableRepoSource.PUBLIC_PROJECT;
        }
        if (ownedByCaller) {
            return AttachableRepoSource.OWNED_BY_ME;
        }
        return null;
    }
}
