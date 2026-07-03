package io.autoint.service.repo;

import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.dto.repo.RepoDetailResponse;
import io.autoint.dto.repo.RepoSettingsResponse;
import io.autoint.dto.repo.RepoSummaryResponse;
import io.autoint.dto.repo.UpdateRepoRequest;
import io.autoint.entity.Project;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoStatus;
import io.autoint.event.RepoReconnectedEvent;
import io.autoint.event.RepoUpdatedEvent;
import io.autoint.event.WebhookRefreshedEvent;
import io.autoint.event.ProjectReposUpdatedEvent;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.project.ProjectRepoAttachmentService;
import io.autoint.service.project.ProjectService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RepoService {

    private final AuthorizationService authorizationService;
    private final RepoRepository repoRepository;
    private final PullRequestRepository pullRequestRepository;
    private final PullRequestAnalysisRunRepository analysisRunRepository;
    private final ProjectService projectService;
    private final ProjectRepoAttachmentRepository projectRepoAttachmentRepository;
    private final ProjectRepoAttachmentService projectRepoAttachmentService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<RepoSummaryResponse> listRepos(UUID projectId, UUID callerId) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN,
                ProjectRole.CONTRIBUTOR,
                ProjectRole.VIEWER);

        projectService.findProject(projectId);
        return projectRepoAttachmentRepository.findReposByProjectId(projectId)
                .stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RepoDetailResponse getRepo(UUID repoId, UUID projectId, UUID callerId) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN,
                ProjectRole.CONTRIBUTOR,
                ProjectRole.VIEWER);

        projectService.findProject(projectId);
        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        return toDetail(repo);
    }

    @Transactional
    public RepoDetailResponse updateRepo(UUID repoId, UUID projectId, UUID callerId, UpdateRepoRequest req) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        Project project = projectService.findProject(projectId);
        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        UUID orgId = project.getOrganization().getId();

        if (Boolean.TRUE.equals(req.getReconnect())) {
            if (repo.getStatus() != RepoStatus.DISCONNECTED) {
                throw new BadRequestException(
                        "Repository is not in DISCONNECTED state and cannot be reconnected: " + repoId);
            }
            repo.setStatus(RepoStatus.CONNECTED);
            eventPublisher.publishEvent(new RepoReconnectedEvent(repoId, orgId, callerId));
        }

        applyRepoUpdates(repo, req);

        if (Boolean.TRUE.equals(req.getRefreshWebhook())) {
            repo.setWebhookSecret(UUID.randomUUID().toString());
            eventPublisher.publishEvent(new WebhookRefreshedEvent(repoId, orgId, callerId));
        }

        Repo saved = repoRepository.save(repo);

        if (!Boolean.TRUE.equals(req.getReconnect())) {
            eventPublisher.publishEvent(new RepoUpdatedEvent(saved.getId(), orgId, callerId));
        }

        return toDetail(saved);
    }

    @Transactional
    public void deleteRepo(UUID repoId, UUID projectId, UUID callerId, boolean deleteAnalysisHistory) {
        authorizationService.requireRole(
                callerId,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.ADMIN);

        Repo repo = findRepo(repoId);
        assertRepoLinkedToProject(repoId, projectId);
        projectRepoAttachmentService.detachRepo(projectId, repo.getId());
        eventPublisher.publishEvent(new ProjectReposUpdatedEvent(projectId, callerId));
    }

    private void assertRepoLinkedToProject(UUID repoId, UUID projectId) {
        if (!projectRepoAttachmentRepository.existsByProject_IdAndRepo_Id(projectId, repoId)) {
            throw new NotFoundException(
                    "Repository " + repoId + " is not linked to project " + projectId);
        }
    }

    private Repo findRepo(UUID repoId) {
        return repoRepository.findById(repoId)
                .orElseThrow(() -> new NotFoundException("Repository not found: " + repoId));
    }

    private void applyRepoUpdates(Repo repo, UpdateRepoRequest req) {
        if (req.getDefaultBranch() != null) {
            repo.setDefaultBranch(req.getDefaultBranch().trim());
        }
        if (req.getAccessTokenRef() != null) {
            repo.setAccessToken(trimToNull(req.getAccessTokenRef()));
        }
        if (req.getAutoAnalyze() != null) {
            repo.setAutoAnalyze(req.getAutoAnalyze());
        }
        if (req.getSeverityThreshold() != null) {
            repo.setSeverityThreshold(req.getSeverityThreshold());
        }
        if (req.getRequiredApprovals() != null) {
            repo.setRequiredApprovals(req.getRequiredApprovals());
        }
    }

    private RepoSummaryResponse toSummaryResponse(Repo repo) {
        long totalPRsAnalyzed = pullRequestRepository.countByRepoIdAndAnalysisStatusCompleted(repo.getId());
        long breakingChangesDetected = analysisRunRepository
                .countByPullRequest_RepoIdAndStatus(repo.getId(), AnalysisStatus.COMPLETED);
        return RepoSummaryResponse.builder()
                .id(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .fullName(repo.getFullName())
                .status(repo.getStatus().name())
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .totalPRsAnalyzed((int) totalPRsAnalyzed)
                .breakingChangesDetected((int) breakingChangesDetected)
                .createdAt(repo.getCreatedAt())
                .build();
    }

    private RepoDetailResponse toDetail(Repo repo) {
        RepoSettingsResponse settings = RepoSettingsResponse.builder()
                .enableAutoMergeBlock(repo.getSeverityThreshold() != null)
                .severityThreshold(repo.getSeverityThreshold() != null ? repo.getSeverityThreshold().name() : null)
                .requiredApprovals(repo.getRequiredApprovals())
                .build();
        return RepoDetailResponse.builder()
                .id(repo.getId())
                .name(repo.getName())
                .provider(repo.getProvider().name())
                .fullName(repo.getFullName())
                .repositoryUrl(repo.getRepositoryUrl())
                .defaultBranch(repo.getDefaultBranch())
                .webhookUrl(repo.getWebhookUrl())
                .webhookStatus(repo.getWebhookStatus().name())
                .autoAnalyze(repo.isAutoAnalyze())
                .dependencyCount(0)
                .apiEndpointCount(0)
                .lastAnalyzedAt(repo.getLastAnalyzedAt())
                .projectCount((int) projectRepoAttachmentRepository.countByRepoId(repo.getId()))
                .createdAt(repo.getCreatedAt())
                .updatedAt(repo.getUpdatedAt())
                .settings(settings)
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
