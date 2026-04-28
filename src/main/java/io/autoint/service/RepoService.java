package io.autoint.service;

import io.autoint.constant.RepoConstants;
import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.event.RepoDeletedEvent;
import io.autoint.event.RepoUpdatedEvent;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.ProjectNotFoundException;
import io.autoint.exception.ProjectRepoLinkNotFoundException;
import io.autoint.exception.RepoBelongsToDifferentOrganizationException;
import io.autoint.exception.RepoAlreadyLinkedException;
import io.autoint.exception.RepoNotFoundException;
import io.autoint.model.dto.request.AddRepoToProjectRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.dto.response.ProjectRepoResponse;
import io.autoint.model.dto.response.RepoDetailResponse;
import io.autoint.model.entity.OrganizationMembership;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.ProjectRepo;
import io.autoint.model.entity.Repo;
import io.autoint.repository.OrganizationMembershipRepository;
import io.autoint.repository.ProjectMembershipRepository;
import io.autoint.repository.ProjectRepoRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.RepoRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepoService {

    private final RepoRepository repoRepository;
    private final ProjectRepoRepository projectRepoRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final ProjectRepository projectRepository;
    private final ApplicationEventPublisher eventPublisher;

    public RepoService(RepoRepository repoRepository,
                       ProjectRepoRepository projectRepoRepository,
                       OrganizationMembershipRepository organizationMembershipRepository,
                       ProjectMembershipRepository projectMembershipRepository,
                       ProjectRepository projectRepository,
                       ApplicationEventPublisher eventPublisher) {
        this.repoRepository = repoRepository;
        this.projectRepoRepository = projectRepoRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.projectMembershipRepository = projectMembershipRepository;
        this.projectRepository = projectRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ProjectRepoResponse linkRepoToProject(UUID projectId, UUID callerId, AddRepoToProjectRequest req) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        String normalizedFullName = req.getFullName().trim().toLowerCase();
        Repo repo = repoRepository.findByProviderAndFullName(req.getProvider(), normalizedFullName)
            .map(existingRepo -> {
                if (!repoRepository.existsByIdAndOrganizationId(existingRepo.getId(), project.getOrganization().getId())) {
                    throw new RepoBelongsToDifferentOrganizationException(
                        "Repository belongs to a different organization.");
                }
                return existingRepo;
            })
            .orElseGet(() -> repoRepository.save(
                Repo.builder()
                    .organizationId(project.getOrganization().getId())
                    .provider(req.getProvider())
                    .fullName(normalizedFullName)
                    .defaultBranch(req.getDefaultBranch() == null || req.getDefaultBranch().isBlank()
                        ? RepoConstants.DEFAULT_BRANCH
                        : req.getDefaultBranch().trim())
                    .accessTokenRef(trimToNull(req.getAccessTokenRef()))
                    .build()
            ));

        if (projectRepoRepository.existsByProjectIdAndRepoId(projectId, repo.getId())) {
            throw new RepoAlreadyLinkedException("Repository already linked to this project: " + normalizedFullName);
        }

        ProjectRepo savedLink = projectRepoRepository.save(
            ProjectRepo.builder()
                .project(project)
                .repo(repo)
                .linkedBy(callerId)
                .build()
        );

        // ⚠️ REVIEW LATER: verify_repository_access and start_initial_repository_scan async side effects not yet implemented.
        return toProjectRepoResponse(savedLink);
    }

    @Transactional
    public void unlinkRepoFromProject(UUID projectId, UUID repoId, UUID callerId) {
        Project project = findProject(projectId);
        assertOrgOwnerOrAdminOrProjectAdmin(project, callerId);

        ProjectRepo link = projectRepoRepository.findByProjectIdAndRepoId(projectId, repoId)
            .orElseThrow(() -> new ProjectRepoLinkNotFoundException(
                "Repository " + repoId + " is not linked to project " + projectId));

        projectRepoRepository.delete(link);
    }

    @Transactional(readOnly = true)
    public Page<ProjectRepoResponse> listReposByProject(UUID projectId, UUID callerId, Pageable pageable) {
        Project project = findProject(projectId);
        assertOrgMember(project.getOrganization().getId(), callerId);

        return projectRepoRepository.findByProjectId(projectId, pageable)
            .map(this::toProjectRepoResponse);
    }

    @Transactional(readOnly = true)
    public RepoDetailResponse getRepo(UUID repoId, UUID callerId) {
        Repo repo = findRepo(repoId);
        assertOrgMember(repo.getOrganizationId(), callerId);
        return toDetail(repo);
    }

    @Transactional
    public RepoDetailResponse updateRepo(UUID repoId, UUID callerId, UpdateRepoRequest req) {
        Repo repo = findRepo(repoId);
        UUID orgId = resolveAnyManageableOrgId(repo, callerId);

        if (req.getDefaultBranch() != null) {
            repo.setDefaultBranch(req.getDefaultBranch().trim());
        }
        if (req.getAccessTokenRef() != null) {
            repo.setAccessTokenRef(trimToNull(req.getAccessTokenRef()));
        }

        Repo saved = repoRepository.save(repo);
        eventPublisher.publishEvent(new RepoUpdatedEvent(saved.getId(), orgId, callerId));
        // ⚠️ REVIEW LATER: pipeline and aiModel update logic is not implemented.
        return toDetail(saved);
    }

    @Transactional
    public void deleteRepo(UUID repoId, UUID callerId) {
        Repo repo = findRepo(repoId);
        UUID orgId = resolveAnyManageableOrgId(repo, callerId);

        List<ProjectRepo> links = projectRepoRepository.findByRepoId(repoId);
        projectRepoRepository.deleteAll(links);
        repoRepository.delete(repo);

        eventPublisher.publishEvent(new RepoDeletedEvent(repoId, orgId, callerId));
        // ⚠️ REVIEW LATER: remove_repository_webhooks async side effect is not implemented.
    }

    private Repo findRepo(UUID repoId) {
        return repoRepository.findById(repoId)
            .orElseThrow(() -> new RepoNotFoundException("Repository not found: " + repoId));
    }

    private Project findProject(UUID projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
    }

    private UUID resolveAnyAccessibleOrgId(Repo repo, UUID callerId) {
        if (organizationMembershipRepository.existsByOrganizationIdAndUserId(repo.getOrganizationId(), callerId)) {
            return repo.getOrganizationId();
        }
        throw new ForbiddenActionException("You are not allowed to access this repository.");
    }

    private UUID resolveAnyManageableOrgId(Repo repo, UUID callerId) {
        List<ProjectRepo> links = projectRepoRepository.findByRepoId(repo.getId());
        for (ProjectRepo link : links) {
            Project project = link.getProject();
            if (canManageProject(project, callerId)) {
                return project.getOrganization().getId();
            }
        }
        throw new ForbiddenActionException("Only organization owner/admin or project admin can perform this action.");
    }

    private void assertOrgMember(UUID orgId, UUID userId) {
        if (!organizationMembershipRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new ForbiddenActionException("You are not a member of this organization.");
        }
    }

    private void assertOrgOwnerOrAdminOrProjectAdmin(Project project, UUID userId) {
        if (!canManageProject(project, userId)) {
            throw new ForbiddenActionException("Only organization owner/admin or project admin can perform this action.");
        }
    }

    private boolean canManageProject(Project project, UUID userId) {
        boolean isOrgAdminOrOwner = organizationMembershipRepository.findByOrganizationIdAndUserId(
            project.getOrganization().getId(),
            userId
        )
            .map(this::isOrgAdminOrOwner)
            .orElse(false);

        boolean isProjectAdmin = projectMembershipRepository.findByProjectIdAndUserId(project.getId(), userId)
            .map(m -> m.getProjectRole() == ProjectRole.PROJECT_ADMIN)
            .orElse(false);

        return isOrgAdminOrOwner || isProjectAdmin;
    }

    private boolean isOrgAdminOrOwner(OrganizationMembership membership) {
        return membership.getRole() == OrgRole.ORG_OWNER || membership.getRole() == OrgRole.ORG_ADMIN;
    }

    private ProjectRepoResponse toProjectRepoResponse(ProjectRepo link) {
        Repo repo = link.getRepo();
        return ProjectRepoResponse.builder()
            .id(link.getId())
            .repoId(repo.getId())
            .projectId(link.getProject().getId())
            .provider(repo.getProvider().name())
            .fullName(repo.getFullName())
            .defaultBranch(repo.getDefaultBranch())
            .linkedBy(link.getLinkedBy())
            .linkedAt(link.getLinkedAt())
            .build();
    }

    private RepoDetailResponse toDetail(Repo repo) {
        return RepoDetailResponse.builder()
            .id(repo.getId())
            .provider(repo.getProvider().name())
            .fullName(repo.getFullName())
            .defaultBranch(repo.getDefaultBranch())
            .projectCount(projectRepoRepository.findByRepoId(repo.getId()).size())
            .createdAt(repo.getCreatedAt())
            .updatedAt(repo.getUpdatedAt())
            .build();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
