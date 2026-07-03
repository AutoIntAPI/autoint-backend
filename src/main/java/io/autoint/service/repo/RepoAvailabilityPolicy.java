package io.autoint.service.repo;

import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.entity.Repo;
import io.autoint.enums.AvailableRepoSource;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class RepoAvailabilityPolicy {

    private final ProjectRepoAttachmentRepository attachmentRepository;

    public boolean isRepoAvailableForProject(Repo repo, UUID targetProjectId, UUID callerId) {
        boolean alreadyAttached = attachmentRepository.existsByProject_IdAndRepo_Id(targetProjectId, repo.getId());
        AvailableRepoSource source = resolveAvailabilitySource(repo, callerId);
        boolean available = !alreadyAttached && source != null;

        log.info(
                "Repo availability checked. repoId={}, repoFullName={}, targetProjectId={}, callerId={}, available={}, reason={}",
                repo.getId(), repo.getFullName(), targetProjectId, callerId, available,
                availabilityReason(alreadyAttached, source));

        return available;
    }

    public AvailableRepoSource resolveAvailabilitySource(Repo repo, UUID callerId) {
        boolean publicProject = attachmentRepository.existsPublicProjectForRepo(repo.getId());
        boolean ownedByCaller = callerId != null && callerId.equals(repo.getConnectedBy());

        if (publicProject && ownedByCaller) {
            log.debug("Repo availability source resolved. repoId={}, repoFullName={}, callerId={}, source={}",
                    repo.getId(), repo.getFullName(), callerId, AvailableRepoSource.PUBLIC_PROJECT_AND_OWNED_BY_ME);
            return AvailableRepoSource.PUBLIC_PROJECT_AND_OWNED_BY_ME;
        }
        if (publicProject) {
            log.debug("Repo availability source resolved. repoId={}, repoFullName={}, callerId={}, source={}",
                    repo.getId(), repo.getFullName(), callerId, AvailableRepoSource.PUBLIC_PROJECT);
            return AvailableRepoSource.PUBLIC_PROJECT;
        }
        if (ownedByCaller) {
            log.debug("Repo availability source resolved. repoId={}, repoFullName={}, callerId={}, source={}",
                    repo.getId(), repo.getFullName(), callerId, AvailableRepoSource.OWNED_BY_ME);
            return AvailableRepoSource.OWNED_BY_ME;
        }
        log.debug(
                "Repo availability source not found. repoId={}, repoFullName={}, callerId={}, publicProject={}, connectedBy={}",
                repo.getId(), repo.getFullName(), callerId, publicProject, repo.getConnectedBy());
        return null;
    }

    private String availabilityReason(boolean alreadyAttached, AvailableRepoSource source) {
        if (alreadyAttached) {
            return "ALREADY_ATTACHED_TO_TARGET_PROJECT";
        }
        if (source == null) {
            return "NOT_PUBLIC_AND_NOT_OWNED_BY_CALLER";
        }
        return source.name();
    }
}
