package io.autoint.service.pullrequest.workflow;

import io.autoint.dto.pullrequest.AnalysisRunResponse;
import io.autoint.entity.*;
import io.autoint.enums.*;
import io.autoint.exception.ConflictException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AnalysisRunPersistenceService {
    private final PullRequestRepository pullRequestRepository;
    private final PullRequestAnalysisRunRepository runRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRepoAttachmentRepository attachmentRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PullRequestAnalysisRun create(UUID projectId, UUID prId, UUID userId, AnalysisTrigger trigger) {
        PullRequest pr = pullRequestRepository.findByIdForUpdate(prId)
                .orElseThrow(() -> new NotFoundException("Pull request not found: " + prId));
        if (!attachmentRepository.existsByProject_IdAndRepo_Id(projectId, pr.getRepo().getId())) {
            throw new NotFoundException("Pull request does not belong to project: " + projectId);
        }
        if (runRepository.existsByProjectIdAndPullRequestIdAndStatusIn(projectId, prId,
                List.of(AnalysisStatus.PENDING, AnalysisStatus.IN_PROGRESS))) {
            throw new ConflictException("Analysis is already in progress for this project and pull request.");
        }
        runRepository.findByProjectIdAndPullRequestIdOrderByCreatedAtDesc(projectId, prId)
                .forEach(existing -> existing.setCurrent(false));
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        if (!project.isActive()) {
            throw new ConflictException("Manual workflows are unavailable for archived projects.");
        }
        User user = null;
        // if (userId != null) {
        //     user = userRepository.findById(userId)
        //             .orElseThrow(() -> new NotFoundException("User not found: " + userId));
        // }
        PullRequestAnalysisRun run = PullRequestAnalysisRun.builder()
                .pullRequest(pr).project(project).requestedBy(user).trigger(trigger).build();
        pr.setAnalysisStatus(AnalysisStatus.PENDING);
        PullRequestAnalysisRun saved = runRepository.save(run);
        pr.setAnalysisJobId(saved.getId());
        pullRequestRepository.save(pr);
        return saved;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean tryMarkDispatched(UUID runId) {
        PullRequestAnalysisRun run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new NotFoundException("Analysis run not found: " + runId));
        if (run.getStatus() != AnalysisStatus.PENDING) {
            return false;
        }
        Instant now = Instant.now();
        run.setStatus(AnalysisStatus.IN_PROGRESS);
        run.setStartedAt(now);
        run.setNextPollAt(now.plusSeconds(300));
        run.getPullRequest().setAnalysisStatus(AnalysisStatus.IN_PROGRESS);
        run.getPullRequest().setAnalysisStartedAt(now);
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(UUID runId, String code, String message) {
        PullRequestAnalysisRun run = require(runId);
        run.setStatus(AnalysisStatus.FAILED);
        run.setErrorCode(code);
        run.setErrorMessage(message);
        run.setCompletedAt(Instant.now());
        if (run.isCurrent()) {
            run.getPullRequest().setAnalysisStatus(AnalysisStatus.FAILED);
            run.getPullRequest().setAnalysisCompletedAt(run.getCompletedAt());
        }
    }

    @Transactional(readOnly = true)
    public PullRequestAnalysisRun require(UUID id) {
        return runRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Analysis run not found: " + id));
    }

    @Transactional(readOnly = true)
    public PullRequestAnalysisRun requireDetailed(UUID id) {
        return runRepository.findDetailedById(id)
                .orElseThrow(() -> new NotFoundException("Analysis run not found: " + id));
    }

    public AnalysisRunResponse toResponse(PullRequestAnalysisRun run) {
        PullRequest pr = run.getPullRequest();
        String repoName = pr != null && pr.getRepo() != null ? pr.getRepo().getName() : null;
        String repoFullName = pr != null && pr.getRepo() != null ? pr.getRepo().getFullName() : null;
        return AnalysisRunResponse.builder().id(run.getId()).status(run.getStatus().name())
                .trigger(run.getTrigger().name()).current(run.isCurrent())
                .summary(run.getSummary()).confidence(run.getConfidence())
                .suggestedActions(run.getSuggestedActions() != null ? new java.util.ArrayList<>(run.getSuggestedActions()) : java.util.List.of())
                .errorCode(run.getErrorCode()).errorMessage(run.getErrorMessage()).startedAt(run.getStartedAt())
                .completedAt(run.getCompletedAt()).createdAt(run.getCreatedAt())
                .prId(pr != null ? pr.getId() : null)
                .prNumber(pr != null ? String.valueOf(pr.getPrNumber()) : null)
                .prTitle(pr != null ? pr.getTitle() : null)
                .repositoryName(repoName)
                .repositoryFullName(repoFullName)
                .build();
    }
}
