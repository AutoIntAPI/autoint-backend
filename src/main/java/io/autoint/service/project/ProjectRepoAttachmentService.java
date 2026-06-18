package io.autoint.service.project;

import io.autoint.enums.AttachableRepoSource;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoAttachFailureReason;
import io.autoint.enums.RepoAttachStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.exception.BadRequestException;
import io.autoint.dto.repo.AttachRepoListParams;
import io.autoint.dto.repo.BatchAttachReposRequest;
import io.autoint.dto.repo.AttachableRepoPageResponse;
import io.autoint.dto.repo.AttachableRepoResponse;
import io.autoint.dto.repo.BatchAttachReposResponse;
import io.autoint.dto.repo.RepoAttachResultResponse;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectRepoAttachment;
import io.autoint.entity.Repo;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.integration.GitHubRepoGrantService;
import io.autoint.service.repo.RepoAttachabilityPolicy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectRepoAttachmentService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final AuthorizationService authorizationService;
    private final ProjectService projectService;
    private final RepoRepository repoRepository;
    private final ProjectRepoAttachmentRepository attachmentRepository;
    private final RepoAttachabilityPolicy attachabilityPolicy;
    private final GitHubRepoGrantService gitHubRepoGrantService;

    public ProjectRepoAttachmentService(
            AuthorizationService authorizationService,
            ProjectService projectService,
            RepoRepository repoRepository,
            ProjectRepoAttachmentRepository attachmentRepository,
            RepoAttachabilityPolicy attachabilityPolicy,
            GitHubRepoGrantService gitHubRepoGrantService) {
        this.authorizationService = authorizationService;
        this.projectService = projectService;
        this.repoRepository = repoRepository;
        this.attachmentRepository = attachmentRepository;
        this.attachabilityPolicy = attachabilityPolicy;
        this.gitHubRepoGrantService = gitHubRepoGrantService;
    }

    @Transactional(readOnly = true)
    public AttachableRepoPageResponse listAttachable(UUID projectId, UUID callerId, AttachRepoListParams params) {
        projectService.findProject(projectId);
        authorizationService.requireRole(callerId, projectId, ProjectRole.OWNER, ProjectRole.ADMIN);

        RepoProvider provider = params != null && params.getProvider() != null ? params.getProvider() : RepoProvider.GITHUB;
        int page = normalizePage(params != null ? params.getPage() : null);
        int size = normalizeSize(params != null ? params.getSize() : null);
        String query = params != null ? trimToNull(params.getQuery()) : null;

        List<AttachableRepoResponse> all = repoRepository.findByProviderOrderByCreatedAtDesc(provider)
                .stream()
                .filter(repo -> gitHubRepoGrantService.isGrantedByGitHubApp(repo))
                .filter(repo -> attachabilityPolicy.isAttachableToProject(repo, projectId, callerId))
                .filter(repo -> matchesQuery(repo, query))
                .map(repo -> toAttachableResponse(repo, callerId))
                .toList();

        int fromIndex = Math.min(page * size, all.size());
        int toIndex = Math.min(fromIndex + size, all.size());

        return AttachableRepoPageResponse.builder()
                .items(all.subList(fromIndex, toIndex))
                .page(page)
                .size(size)
                .total(all.size())
                .build();
    }

    @Transactional
    public BatchAttachReposResponse attachRepos(UUID projectId, UUID callerId, BatchAttachReposRequest request) {
        Project project = projectService.findProject(projectId);
        authorizationService.requireRole(callerId, projectId, ProjectRole.OWNER, ProjectRole.ADMIN);
        validateRequest(request);

        List<RepoAttachResultResponse> attached = new ArrayList<>();
        List<RepoAttachResultResponse> skipped = new ArrayList<>();
        List<RepoAttachResultResponse> failed = new ArrayList<>();

        for (UUID repoId : request.getRepoIds()) {
            try {
                Repo repo = repoRepository.findById(repoId).orElse(null);
                if (repo == null) {
                    failed.add(result(repoId, null, RepoAttachStatus.FAILED, RepoAttachFailureReason.REPO_NOT_FOUND));
                    continue;
                }
                if (attachmentRepository.existsByProject_IdAndRepo_Id(projectId, repoId)) {
                    skipped.add(result(repoId, repo.getFullName(), RepoAttachStatus.SKIPPED, RepoAttachFailureReason.ALREADY_ATTACHED));
                    continue;
                }
                if (!gitHubRepoGrantService.isGrantedByGitHubApp(repo)) {
                    failed.add(result(repoId, repo.getFullName(), RepoAttachStatus.FAILED, RepoAttachFailureReason.REPO_NOT_GRANTED_BY_GITHUB_APP));
                    continue;
                }
                if (!attachabilityPolicy.isAttachableToProject(repo, projectId, callerId)) {
                    failed.add(result(repoId, repo.getFullName(), RepoAttachStatus.FAILED, RepoAttachFailureReason.REPO_NOT_ATTACHABLE_BY_VISIBILITY_OR_OWNERSHIP));
                    continue;
                }

                attachmentRepository.save(ProjectRepoAttachment.builder()
                        .project(project)
                        .repo(repo)
                        .attachedBy(callerId)
                        .build());
                attached.add(result(repoId, repo.getFullName(), RepoAttachStatus.ATTACHED, null));
            } catch (RuntimeException ex) {
                failed.add(result(repoId, null, RepoAttachStatus.FAILED, RepoAttachFailureReason.INTERNAL_ERROR));
            }
        }

        return BatchAttachReposResponse.builder()
                .attached(attached)
                .skipped(skipped)
                .failed(failed)
                .build();
    }

    public ProjectRepoAttachment attachCanonicalRepo(Project project, Repo repo, UUID callerId) {
        return attachmentRepository.findByProject_IdAndRepo_Id(project.getId(), repo.getId())
                .orElseGet(() -> attachmentRepository.save(ProjectRepoAttachment.builder()
                        .project(project)
                        .repo(repo)
                        .attachedBy(callerId)
                        .build()));
    }

    public boolean isRepoAttached(UUID projectId, UUID repoId) {
        return attachmentRepository.existsByProject_IdAndRepo_Id(projectId, repoId);
    }

    public void detachRepo(UUID projectId, UUID repoId) {
        attachmentRepository.deleteByProject_IdAndRepo_Id(projectId, repoId);
    }

    private void validateRequest(BatchAttachReposRequest request) {
        if (request == null || request.getRepoIds() == null || request.getRepoIds().isEmpty()) {
            throw new BadRequestException("repoIds is required.");
        }
        Set<UUID> unique = new HashSet<>();
        for (UUID repoId : request.getRepoIds()) {
            if (repoId == null) {
                throw new BadRequestException("repoIds cannot contain null values.");
            }
            if (!unique.add(repoId)) {
                throw new BadRequestException("repoIds cannot contain duplicates.");
            }
        }
    }

    private AttachableRepoResponse toAttachableResponse(Repo repo, UUID callerId) {
        AttachableRepoSource source = attachabilityPolicy.resolveSource(repo, callerId);
        return AttachableRepoResponse.builder()
                .repoId(repo.getId())
                .fullName(repo.getFullName())
                .name(repo.getName())
                .provider(repo.getProvider())
                .repositoryUrl(repo.getRepositoryUrl())
                .source(source)
                .build();
    }

    private RepoAttachResultResponse result(UUID repoId, String fullName, RepoAttachStatus status, RepoAttachFailureReason reason) {
        return RepoAttachResultResponse.builder()
                .repoId(repoId)
                .fullName(fullName)
                .status(status)
                .reason(reason)
                .build();
    }

    private boolean matchesQuery(Repo repo, String query) {
        if (query == null) {
            return true;
        }
        String haystack = (repo.getName() + " " + repo.getFullName()).toLowerCase(Locale.ROOT);
        return haystack.contains(query.toLowerCase(Locale.ROOT));
    }

    private int normalizePage(Integer page) {
        return page == null || page < 0 ? 0 : page;
    }

    private int normalizeSize(Integer size) {
        if (size == null || size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
